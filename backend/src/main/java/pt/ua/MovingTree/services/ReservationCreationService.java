package pt.ua.MovingTree.services;

import java.time.Clock;
import java.time.Instant;
import jakarta.persistence.EntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.domain.ReservationPeriod;
import pt.ua.MovingTree.domain.ReservationValidator;
import pt.ua.MovingTree.dtos.CreateReservationRequest;
import pt.ua.MovingTree.dtos.ReservationResponse;
import pt.ua.MovingTree.dtos.StartImmediateReservationRequest;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.Reservation;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.AppUserStatus;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;
import pt.ua.MovingTree.enums.ReservationStatus;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.InvalidReservationPeriodException;
import pt.ua.MovingTree.exceptions.ReservationConflictException;
import pt.ua.MovingTree.exceptions.ReservationRuleViolationException;
import pt.ua.MovingTree.exceptions.VehicleNotFoundException;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.repositories.MaintenanceTicketRepository;
import pt.ua.MovingTree.repositories.ReservationRepository;
import pt.ua.MovingTree.repositories.TeamVehicleTypeRestrictionRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional
public class ReservationCreationService {
    private final ReservationRepository reservationRepository;
    private final VehicleRepository vehicleRepository;
    private final AppUserRepository userRepository;
    private final MaintenanceTicketRepository maintenanceTicketRepository;
    private final TeamVehicleTypeRestrictionRepository restrictionRepository;
    private final CallerGuard callerGuard;
    private final ReservationValidator reservationValidator;
    private final ReservationLifecycleScheduler lifecycleScheduler;
    private final VehicleLifecycleService vehicleLifecycleService;
    private final EntityManager entityManager;
    private final BatteryTelemetryStore batteryTelemetryStore;
    private final ReservationStatusHistoryService statusHistoryService;
    private final TripPaymentProcessor paymentProcessor;
    private final MunicipalRulesService municipalRulesService;
    private final Clock clock;

    public ReservationCreationService(
            ReservationRepository reservationRepository,
            VehicleRepository vehicleRepository,
            AppUserRepository userRepository,
            MaintenanceTicketRepository maintenanceTicketRepository,
            TeamVehicleTypeRestrictionRepository restrictionRepository,
            CallerGuard callerGuard,
            ReservationValidator reservationValidator,
            ReservationLifecycleScheduler lifecycleScheduler,
            VehicleLifecycleService vehicleLifecycleService,
            EntityManager entityManager,
            BatteryTelemetryStore batteryTelemetryStore,
            ReservationStatusHistoryService statusHistoryService,
            TripPaymentProcessor paymentProcessor,
            MunicipalRulesService municipalRulesService,
            Clock clock) {
        this.reservationRepository = reservationRepository;
        this.vehicleRepository = vehicleRepository;
        this.userRepository = userRepository;
        this.maintenanceTicketRepository = maintenanceTicketRepository;
        this.restrictionRepository = restrictionRepository;
        this.callerGuard = callerGuard;
        this.reservationValidator = reservationValidator;
        this.lifecycleScheduler = lifecycleScheduler;
        this.vehicleLifecycleService = vehicleLifecycleService;
        this.entityManager = entityManager;
        this.batteryTelemetryStore = batteryTelemetryStore;
        this.statusHistoryService = statusHistoryService;
        this.paymentProcessor = paymentProcessor;
        this.municipalRulesService = municipalRulesService;
        this.clock = clock;
    }

    public ReservationResponse create(CreateReservationRequest request) {
        ReservationPeriod period = toPeriod(request.startAt(), request.endAt());
        if (period.startAt().isBefore(clock.instant())) {
            throw new InvalidReservationPeriodException("Reservation startAt cannot be in the past");
        }
        return createReservation(request.vehicleId(), period, false);
    }

    public ReservationResponse startImmediate(StartImmediateReservationRequest request) {
        if (request.durationMinutes() == null || request.durationMinutes() <= 0) {
            throw new InvalidReservationPeriodException();
        }
        Instant now = clock.instant();
        ReservationPeriod period = toPeriod(now, now.plusSeconds(request.durationMinutes() * 60L));
        return createReservation(request.vehicleId(), period, true);
    }

    private ReservationResponse createReservation(
            Long vehicleId, ReservationPeriod period, boolean immediate) {
        Long municipalityId = callerGuard.requireFieldWorker();
        Long userId = callerGuard.requireCallerUserId();
        AppUser user = userRepository.findByMunicipality_IdAndId(municipalityId, userId)
                .orElseThrow(() -> new ForbiddenOperationException("Reservation caller is not a municipality user"));
        if (user.getRole() != AppUserRole.FIELD_WORKER || user.getStatus() != AppUserStatus.ACTIVE) {
            throw new ForbiddenOperationException("Only active field workers can create reservations");
        }

        var vehicle = vehicleRepository.findForReservation(vehicleId, municipalityId)
                .orElseThrow(() -> new VehicleNotFoundException(vehicleId));
        if (immediate && vehicle.getStatus() == VehicleStatus.RESERVED) {
            lifecycleScheduler.synchronize(period.startAt());
        }
        var municipality = vehicle.getMunicipality();
        var rules = municipalRulesService.current(municipalityId, clock.instant());
        boolean restricted = restrictionRepository.isRestricted(
                municipalityId, user.getTeam().getId(), vehicle.getVehicleType().getId(), rules.getId());
        int maxDurationMinutes = rules.getMaxTripDurationMinutes();
        int minBatteryPercent = rules.getMinimumBatteryPercent();

        Double batteryPercent = batteryTelemetryStore
                .latest(municipality.getName(), vehicle.getUniqueSerial())
                .map(BatteryTelemetryStore.BatteryReading::level)
                .orElse(vehicle.getBatteryPercent());
        reservationValidator.validate(
                vehicle.isActive(),
                vehicle.getStatus(),
                batteryPercent,
                restricted,
                period,
                maxDurationMinutes,
                minBatteryPercent);

        if (maintenanceTicketRepository.existsByVehicle_IdAndStatusNot(
                vehicle.getId(), MaintenanceTicketStatus.CLOSED)) {
            throw new ReservationRuleViolationException(
                    "Maintenance", "vehicle has an open maintenance ticket");
        }

        if (vehicle.getLastFaultType() != null || vehicle.isPendingMaintenance()) {
            throw new ReservationRuleViolationException(
                    "Vehicle availability", "vehicle is currently unavailable");
        }

        if (reservationRepository.existsOverlapping(
                vehicle.getId(), period.startAt(), period.endAt(), ReservationStatus.ACTIVE_STATUSES)) {
            throw new ReservationConflictException();
        }

        Reservation reservation = new Reservation(
                municipality,
                vehicle,
                user,
                user.getTeam(),
                period.startAt(),
                period.endAt(),
                rules,
                rules.snapshot(municipalRulesService.restrictions(rules)));
        Reservation saved;
        try {
            saved = reservationRepository.saveAndFlush(reservation);
            entityManager.refresh(saved);
        } catch (DataIntegrityViolationException exception) {
            throw new ReservationConflictException();
        }
        statusHistoryService.record(saved, ReservationStatus.CONFIRMED);
        paymentProcessor.holdDeposit(saved);
        if (immediate) {
            vehicleLifecycleService.changeStatus(vehicle, VehicleStatus.RESERVED, "Immediate use started");
        } else {
            lifecycleScheduler.synchronize(clock.instant());
        }
        return ReservationResponse.from(saved);
    }

    private ReservationPeriod toPeriod(Instant startAt, Instant endAt) {
        try {
            return new ReservationPeriod(startAt, endAt);
        } catch (IllegalArgumentException exception) {
            throw new InvalidReservationPeriodException();
        }
    }
}
