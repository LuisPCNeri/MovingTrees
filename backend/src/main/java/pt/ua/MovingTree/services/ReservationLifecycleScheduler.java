package pt.ua.MovingTree.services;

import java.time.Instant;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.entities.Reservation;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.repositories.ReservationRepository;

@Service
public class ReservationLifecycleScheduler {
    private final ReservationRepository reservationRepository;
    private final VehicleLifecycleService vehicleLifecycleService;

    public ReservationLifecycleScheduler(
            ReservationRepository reservationRepository,
            VehicleLifecycleService vehicleLifecycleService) {
        this.reservationRepository = reservationRepository;
        this.vehicleLifecycleService = vehicleLifecycleService;
    }

    @Scheduled(fixedDelayString = "${reservation.scheduler.fixed-delay-ms:60000}")
    @Transactional
    public void processReservationWindows() {
        synchronize(Instant.now());
    }

    @Transactional
    public void synchronize(Instant now) {
        for (Reservation reservation : reservationRepository.findConfirmedEndedAt(now)) {
            if (reservation.getVehicle().getStatus() == VehicleStatus.RESERVED) {
                vehicleLifecycleService.changeStatus(
                        reservation.getVehicle(), VehicleStatus.AVAILABLE, "Reservation window ended");
            }
            reservation.complete();
        }
        for (Reservation reservation : reservationRepository.findConfirmedInProgressAt(now)) {
            if (reservation.getVehicle().getStatus() == VehicleStatus.AVAILABLE) {
                vehicleLifecycleService.changeStatus(
                        reservation.getVehicle(), VehicleStatus.RESERVED, "Reservation window started");
            }
        }
    }
}
