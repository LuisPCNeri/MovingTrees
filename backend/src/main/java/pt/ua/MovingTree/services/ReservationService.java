package pt.ua.MovingTree.services;

import java.time.Instant;
import java.util.List;
import jakarta.persistence.EntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.domain.ReservationPeriod;
import pt.ua.MovingTree.domain.ReservationValidator;
import pt.ua.MovingTree.dtos.CreateReservationRequest;
import pt.ua.MovingTree.dtos.ReservationResponse;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.Reservation;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.AppUserStatus;
import pt.ua.MovingTree.enums.ReservationStatus;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.InvalidReservationPeriodException;
import pt.ua.MovingTree.exceptions.ReservationConflictException;
import pt.ua.MovingTree.exceptions.VehicleNotFoundException;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.repositories.ReservationRepository;
import pt.ua.MovingTree.repositories.TeamVehicleTypeRestrictionRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional
public class ReservationService {
    private static final List<ReservationStatus> ACTIVE_STATUSES =
            List.of(ReservationStatus.CONFIRMED, ReservationStatus.IN_PROGRESS);

    private final ReservationRepository reservationRepository;
    private final VehicleRepository vehicleRepository;
    private final AppUserRepository userRepository;
    private final TeamVehicleTypeRestrictionRepository restrictionRepository;
    private final CallerGuard callerGuard;
    private final ReservationValidator reservationValidator;
    private final ReservationLifecycleScheduler lifecycleScheduler;
    private final EntityManager entityManager;
    private final BatteryTelemetryStore batteryTelemetryStore;

    public ReservationService(
            ReservationRepository reservationRepository,
            VehicleRepository vehicleRepository,
            AppUserRepository userRepository,
            TeamVehicleTypeRestrictionRepository restrictionRepository,
            CallerGuard callerGuard,
            ReservationValidator reservationValidator,
            ReservationLifecycleScheduler lifecycleScheduler,
            EntityManager entityManager,
            BatteryTelemetryStore batteryTelemetryStore) {
        this.reservationRepository = reservationRepository;
        this.vehicleRepository = vehicleRepository;
        this.userRepository = userRepository;
        this.restrictionRepository = restrictionRepository;
        this.callerGuard = callerGuard;
        this.lifecycleScheduler = lifecycleScheduler;
        this.reservationValidator = reservationValidator;
        this.entityManager = entityManager;
        this.batteryTelemetryStore = batteryTelemetryStore;
    }

    public ReservationResponse create(CreateReservationRequest request) {
        Long municipalityId = callerGuard.requireFieldWorker();
        Long userId = callerGuard.requireCallerUserId();
        AppUser user = userRepository.findByMunicipality_IdAndId(municipalityId, userId)
                .orElseThrow(() -> new ForbiddenOperationException("Reservation caller is not a municipality user"));
        if (user.getRole() != AppUserRole.FIELD_WORKER || user.getStatus() != AppUserStatus.ACTIVE) {
            throw new ForbiddenOperationException("Only active field workers can create reservations");
        }

        var period = toPeriod(request);
        var vehicle = vehicleRepository.findByIdAndMunicipality_IdAndDeletedFalse(request.vehicleId(), municipalityId)
                .orElseThrow(() -> new VehicleNotFoundException(request.vehicleId()));
        var municipality = vehicle.getMunicipality();
        boolean restricted = restrictionRepository.isRestricted(
                municipalityId, user.getTeam().getId(), vehicle.getVehicleType().getId());
        int maxDurationMinutes = municipality.getMaxReservationDurationMinutes();
        int minBatteryPercent = municipality.getMinReservationBatteryPercent();
        int pickupWindowMinutes = municipality.getReservationPickupWindowMinutes();

        Double batteryPercent = batteryTelemetryStore
                .latest(municipality.getName(), vehicle.getUniqueSerial())
                .map(BatteryTelemetryStore.BatteryReading::level)
                .orElse(null);
        reservationValidator.validate(
                vehicle.isActive(),
                vehicle.getStatus(),
                batteryPercent,
                restricted,
                period,
                maxDurationMinutes,
                minBatteryPercent);

        if (reservationRepository.existsOverlapping(
                vehicle.getId(), period.startAt(), period.endAt(), ACTIVE_STATUSES)) {
            throw new ReservationConflictException();
        }

        Reservation reservation = new Reservation(
                municipality,
                vehicle,
                user,
                user.getTeam(),
                period.startAt(),
                period.endAt(),
                maxDurationMinutes,
                minBatteryPercent,
                pickupWindowMinutes);
        try {
            Reservation saved = reservationRepository.saveAndFlush(reservation);
            entityManager.refresh(saved);
            lifecycleScheduler.synchronize(Instant.now());
            return ReservationResponse.from(saved);
        } catch (DataIntegrityViolationException exception) {
            throw new ReservationConflictException();
        }
    }

    private ReservationPeriod toPeriod(CreateReservationRequest request) {
        try {
            return new ReservationPeriod(request.startAt(), request.endAt());
        } catch (IllegalArgumentException exception) {
            throw new InvalidReservationPeriodException();
        }
    }
}
