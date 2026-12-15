package pt.ua.MovingTree.services;

import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.ReservationResponse;
import pt.ua.MovingTree.entities.Reservation;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.enums.ReservationStatus;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.ReservationNotCancellableException;
import pt.ua.MovingTree.exceptions.ReservationNotFoundException;
import pt.ua.MovingTree.repositories.ReservationRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional
public class ReservationCancellationService {
    private final ReservationRepository reservationRepository;
    private final CallerGuard callerGuard;
    private final ReservationStatusHistoryService statusHistoryService;
    private final TripPaymentProcessor paymentProcessor;
    private final VehicleLifecycleService vehicleLifecycleService;
    private final Clock clock;

    public ReservationCancellationService(
            ReservationRepository reservationRepository,
            CallerGuard callerGuard,
            ReservationStatusHistoryService statusHistoryService,
            TripPaymentProcessor paymentProcessor,
            VehicleLifecycleService vehicleLifecycleService,
            Clock clock) {
        this.reservationRepository = reservationRepository;
        this.callerGuard = callerGuard;
        this.statusHistoryService = statusHistoryService;
        this.paymentProcessor = paymentProcessor;
        this.vehicleLifecycleService = vehicleLifecycleService;
        this.clock = clock;
    }

    public ReservationResponse cancel(Long id) {
        Long municipalityId = callerGuard.requireFieldWorker();
        Long userId = callerGuard.requireCallerUserId();
        Reservation reservation = reservationRepository.findWithDetailsByIdAndMunicipality_Id(id, municipalityId)
                .orElseThrow(() -> new ReservationNotFoundException(id));
        if (!reservation.getUser().getId().equals(userId)) {
            throw new ForbiddenOperationException("You do not have permission to cancel this reservation");
        }
        if (reservation.getStatus() != ReservationStatus.CONFIRMED
                || reservation.getVehicle().getStatus() == VehicleStatus.IN_USE) {
            throw new ReservationNotCancellableException(cancellationConflictMessage(reservation));
        }

        reservation.cancel();
        reservationRepository.save(reservation);
        statusHistoryService.record(reservation, ReservationStatus.CANCELLED);
        paymentProcessor.releaseDeposit(reservation);
        releaseVehicleIfUnblocked(reservation);
        return ReservationResponse.from(reservation);
    }

    private String cancellationConflictMessage(Reservation reservation) {
        if (reservation.getStatus() == ReservationStatus.IN_PROGRESS
                || reservation.getVehicle().getStatus() == VehicleStatus.IN_USE) {
            return "Reservation cannot be cancelled after the trip has started";
        }
        return "Reservation is not cancellable in status " + reservation.getStatus();
    }

    private void releaseVehicleIfUnblocked(Reservation reservation) {
        Vehicle vehicle = reservation.getVehicle();
        if (vehicle.getStatus() != VehicleStatus.RESERVED) {
            return;
        }
        boolean stillOccupied = reservationRepository.existsActiveAtExcluding(
                vehicle.getId(), reservation.getId(), clock.instant(), ReservationStatus.ACTIVE_STATUSES);
        if (!stillOccupied) {
            vehicleLifecycleService.changeStatus(vehicle, VehicleStatus.AVAILABLE, "Reservation cancelled");
        }
    }
}
