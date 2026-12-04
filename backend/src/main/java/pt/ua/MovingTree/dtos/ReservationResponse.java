package pt.ua.MovingTree.dtos;

import java.time.Instant;
import pt.ua.MovingTree.entities.Reservation;
import pt.ua.MovingTree.enums.ReservationStatus;

public record ReservationResponse(
        Long id,
        ReservationStatus status,
        Long vehicleId,
        Long userId,
        Long teamId,
        String vehicleName,
        String vehicleCode,
        String hubName,
        Instant startAt,
        Instant endAt,
        Instant pickupDeadline,
        Integer maxDurationMinutesSnapshot,
        Integer minBatteryPercentSnapshot,
        Integer pickupWindowMinutesSnapshot,
        Instant createdAt) {

    public static ReservationResponse from(Reservation reservation) {
        var vehicle = reservation.getVehicle();
        return new ReservationResponse(
                reservation.getId(),
                reservation.getStatus(),
                vehicle.getId(),
                reservation.getUser().getId(),
                reservation.getTeam().getId(),
                vehicle.getVehicleType().getName(),
                vehicle.getUniqueSerial(),
                vehicle.getHub() == null ? null : vehicle.getHub().getName(),
                reservation.getStartAt(),
                reservation.getEndAt(),
                reservation.getStartAt().plusSeconds(reservation.getPickupWindowMinutesSnapshot() * 60L),
                reservation.getMaxDurationMinutesSnapshot(),
                reservation.getMinBatteryPercentSnapshot(),
                reservation.getPickupWindowMinutesSnapshot(),
                reservation.getCreatedAt());
    }
}
