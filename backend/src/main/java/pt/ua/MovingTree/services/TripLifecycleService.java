package pt.ua.MovingTree.services;

import java.time.Clock;
import java.time.Duration;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.EndTripRequest;
import pt.ua.MovingTree.dtos.StartTripRequest;
import pt.ua.MovingTree.dtos.TripDetailsResponse;
import pt.ua.MovingTree.entities.Trip;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.ReservationStatus;
import pt.ua.MovingTree.enums.TripStatus;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.HubNotFoundException;
import pt.ua.MovingTree.exceptions.ReservationNotFoundException;
import pt.ua.MovingTree.exceptions.TripConflictException;
import pt.ua.MovingTree.exceptions.TripNotFoundException;
import pt.ua.MovingTree.repositories.HubRepository;
import pt.ua.MovingTree.repositories.MaintenanceTicketRepository;
import pt.ua.MovingTree.repositories.ReservationRepository;
import pt.ua.MovingTree.repositories.TripRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional
public class TripLifecycleService {
    private final TripRepository tripRepository;
    private final ReservationRepository reservationRepository;
    private final HubRepository hubRepository;
    private final MaintenanceTicketRepository ticketRepository;
    private final VehicleLifecycleService vehicleLifecycleService;
    private final ReservationStatusHistoryService reservationHistoryService;
    private final TripDistanceService distanceService;
    private final TripPaymentProcessor paymentProcessor;
    private final HubOccupancyMonitor occupancyMonitor;
    private final CallerGuard callerGuard;
    private final Clock clock;

    public TripLifecycleService(
            TripRepository tripRepository,
            ReservationRepository reservationRepository,
            HubRepository hubRepository,
            MaintenanceTicketRepository ticketRepository,
            VehicleLifecycleService vehicleLifecycleService,
            ReservationStatusHistoryService reservationHistoryService,
            TripDistanceService distanceService,
            TripPaymentProcessor paymentProcessor,
            HubOccupancyMonitor occupancyMonitor,
            CallerGuard callerGuard,
            Clock clock) {
        this.tripRepository = tripRepository;
        this.reservationRepository = reservationRepository;
        this.hubRepository = hubRepository;
        this.ticketRepository = ticketRepository;
        this.vehicleLifecycleService = vehicleLifecycleService;
        this.reservationHistoryService = reservationHistoryService;
        this.distanceService = distanceService;
        this.paymentProcessor = paymentProcessor;
        this.occupancyMonitor = occupancyMonitor;
        this.callerGuard = callerGuard;
        this.clock = clock;
    }

    public TripDetailsResponse start(StartTripRequest request) {
        var caller = callerGuard.requireFieldWorkerTripViewer();
        var reservation = reservationRepository
                .findWithDetailsByIdAndMunicipality_Id(request.reservationId(), caller.municipalityId())
                .orElseThrow(() -> new ReservationNotFoundException(request.reservationId()));
        if (!reservation.getUser().getId().equals(caller.userId())) {
            throw new ForbiddenOperationException("You do not have permission to start this reservation");
        }
        var now = clock.instant();
        if (reservation.getStatus() != ReservationStatus.CONFIRMED
                || reservation.getStartAt().isAfter(now)
                || !reservation.getEndAt().isAfter(now)) {
            throw new TripConflictException("Reservation is not currently valid for starting a trip");
        }
        if (reservation.getVehicle().getStatus() != VehicleStatus.RESERVED) {
            throw new TripConflictException("Vehicle is not reserved for this trip");
        }
        if (tripRepository.existsByReservation_Id(reservation.getId())) {
            throw new TripConflictException("Reservation already has a trip");
        }
        var origin = reservation.getVehicle().getHub();
        if (origin == null) {
            throw new TripConflictException("Vehicle has no origin hub");
        }
        reservation.startTrip();
        reservationRepository.save(reservation);
        reservationHistoryService.record(reservation, ReservationStatus.IN_PROGRESS);
        vehicleLifecycleService.changeStatus(reservation.getVehicle(), VehicleStatus.IN_USE, "Trip started");
        Trip trip = tripRepository.saveAndFlush(new Trip(reservation, now, origin));
        return TripDetailsResponse.from(trip, Duration.ZERO);
    }

    public TripDetailsResponse end(Long tripId, EndTripRequest request) {
        var caller = callerGuard.requireFieldWorkerTripViewer();
        Trip trip = tripRepository.findWithDetailsByIdAndMunicipality_Id(tripId, caller.municipalityId())
                .orElseThrow(() -> new TripNotFoundException(tripId));
        if (!trip.getUser().getId().equals(caller.userId())) {
            throw new ForbiddenOperationException("You do not have permission to end this trip");
        }
        if (trip.getStatus() != TripStatus.ACTIVE) {
            throw new TripConflictException("Trip is already closed");
        }
        var hub = hubRepository.findByIdAndMunicipality_Id(request.hubId(), caller.municipalityId())
                .orElseThrow(() -> new HubNotFoundException(request.hubId()));
        var endAt = clock.instant();
        var distance = distanceService.distanceKm(trip.getVehicle().getId(), trip.getStartedAt(), endAt);
        var origin = trip.getOriginHub();
        trip.finish(hub, endAt, distance);
        trip.getVehicle().transferTo(hub);
        trip.getReservation().complete();
        var ticketOpen = ticketRepository.existsByVehicle_IdAndStatusNot(
                trip.getVehicle().getId(), pt.ua.MovingTree.enums.MaintenanceTicketStatus.CLOSED);
        if (!ticketOpen) {
            vehicleLifecycleService.changeStatus(trip.getVehicle(), VehicleStatus.AVAILABLE, "Trip ended");
        } else {
            vehicleLifecycleService.changeStatus(trip.getVehicle(), VehicleStatus.MAINTENANCE,
                    "Trip ended with an open maintenance ticket");
        }
        tripRepository.saveAndFlush(trip);
        reservationRepository.save(trip.getReservation());
        paymentProcessor.process(trip);
        occupancyMonitor.recalculate(origin);
        if (!origin.getId().equals(hub.getId())) {
            occupancyMonitor.recalculate(hub);
        }
        return TripDetailsResponse.from(trip, Duration.between(trip.getStartedAt(), endAt));
    }

    @Transactional(readOnly = true)
    public TripDetailsResponse get(Long tripId) {
        var caller = callerGuard.requireReservationViewer();
        Trip trip = tripRepository.findWithDetailsByIdAndMunicipality_Id(tripId, caller.municipalityId())
                .orElseThrow(() -> new TripNotFoundException(tripId));
        if (caller.role() == AppUserRole.FIELD_WORKER && !trip.getUser().getId().equals(caller.userId())) {
            throw new ForbiddenOperationException("You do not have permission to view this trip");
        }
        var duration = trip.getEndedAt() == null
                ? Duration.between(trip.getStartedAt(), clock.instant())
                : Duration.between(trip.getStartedAt(), trip.getEndedAt());
        return TripDetailsResponse.from(trip, duration);
    }
}
