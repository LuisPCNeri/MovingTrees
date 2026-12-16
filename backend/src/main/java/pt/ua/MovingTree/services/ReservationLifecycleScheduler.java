package pt.ua.MovingTree.services;

import java.time.Clock;
import java.time.Instant;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.entities.Reservation;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.enums.ReservationStatus;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.repositories.ReservationRepository;

@Service
public class ReservationLifecycleScheduler {
    private final ReservationRepository reservationRepository;
    private final VehicleLifecycleService vehicleLifecycleService;
    private final ReservationStatusHistoryService statusHistoryService;
    private final TripPaymentProcessor paymentProcessor;
    private final Clock clock;

    public ReservationLifecycleScheduler(
            ReservationRepository reservationRepository,
            VehicleLifecycleService vehicleLifecycleService,
            ReservationStatusHistoryService statusHistoryService,
            TripPaymentProcessor paymentProcessor,
            Clock clock) {
        this.reservationRepository = reservationRepository;
        this.vehicleLifecycleService = vehicleLifecycleService;
        this.statusHistoryService = statusHistoryService;
        this.paymentProcessor = paymentProcessor;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${reservation.scheduler.fixed-delay-ms:60000}")
    @Transactional
    public void processReservationWindows() {
        synchronize(clock.instant());
    }

    @Transactional
    public void synchronize(Instant now) {
        expireUncollected(now);
        for (Reservation reservation : reservationRepository.findConfirmedEndedAt(now)) {
            reservation.complete();
            statusHistoryService.record(reservation, ReservationStatus.COMPLETED);
            releaseVehicleIfUnblocked(reservation, now, "Reservation window ended");
        }
        for (Reservation reservation : reservationRepository.findConfirmedInProgressAt(now)) {
            if (reservation.getVehicle().getStatus() == VehicleStatus.AVAILABLE) {
                vehicleLifecycleService.changeStatus(
                        reservation.getVehicle(), VehicleStatus.RESERVED, "Reservation window started");
            }
        }
    }

    private void expireUncollected(Instant now) {
        for (Reservation reservation : reservationRepository.findConfirmedStartedAtOrBefore(now)) {
            if (reservation.getStatus() != ReservationStatus.CONFIRMED) {
                continue;
            }
            if (reservation.getVehicle().getStatus() == VehicleStatus.IN_USE) {
                continue;
            }
            Instant pickupDeadline = reservation.getStartAt()
                    .plusSeconds(reservation.getPickupWindowMinutesSnapshot() * 60L);
            if (pickupDeadline.isAfter(now)) {
                continue;
            }
            reservation.expire();
            reservationRepository.save(reservation);
            statusHistoryService.record(reservation, ReservationStatus.EXPIRED);
            paymentProcessor.releaseDeposit(reservation);
            releaseVehicleIfUnblocked(reservation, now, "Reservation expired");
        }
    }

    private void releaseVehicleIfUnblocked(Reservation reservation, Instant now, String reason) {
        Vehicle vehicle = reservation.getVehicle();
        if (vehicle.getStatus() != VehicleStatus.RESERVED) {
            return;
        }
        boolean stillOccupied = reservationRepository.existsActiveAtExcluding(
                vehicle.getId(), reservation.getId(), now, ReservationStatus.ACTIVE_STATUSES);
        if (!stillOccupied) {
            vehicleLifecycleService.changeStatus(vehicle, VehicleStatus.AVAILABLE, reason);
        }
    }
}
