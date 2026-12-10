package pt.ua.MovingTree.dtos;

import java.math.BigDecimal;
import java.time.Instant;
import pt.ua.MovingTree.entities.Reservation;
import pt.ua.MovingTree.entities.Trip;
import pt.ua.MovingTree.enums.ReservationStatus;
import pt.ua.MovingTree.enums.TripStatus;

public record TripResponse(
        Long id,
        TripStatus status,
        Long vehicleId,
        String vehicleName,
        String vehicleCode,
        Long hubId,
        String hubName,
        Instant startAt,
        Instant endAt,
        BigDecimal depositCharge,
        BigDecimal overtimeCharge,
        BigDecimal totalCharge) {

    public static TripResponse from(Reservation reservation) {
        var vehicle = reservation.getVehicle();
        BigDecimal deposit = reservation.getDepositCharge();
        BigDecimal overtime = reservation.getOvertimeCharge();
        return new TripResponse(
                reservation.getId(),
                reservation.getStatus() == ReservationStatus.IN_PROGRESS ? TripStatus.ACTIVE : TripStatus.PAST,
                vehicle.getId(),
                vehicle.getVehicleType().getName(),
                vehicle.getUniqueSerial(),
                vehicle.getHub() == null ? null : vehicle.getHub().getId(),
                vehicle.getHub() == null ? null : vehicle.getHub().getName(),
                reservation.getStartAt(),
                reservation.getEndAt(),
                deposit,
                overtime,
                deposit.add(overtime));
    }

    public static TripResponse from(Trip trip) {
        var reservation = trip.getReservation();
        var vehicle = trip.getVehicle();
        var hub = trip.getEndHub() == null ? trip.getOriginHub() : trip.getEndHub();
        BigDecimal deposit = reservation.getDepositCharge();
        BigDecimal overtime = reservation.getOvertimeCharge();
        return new TripResponse(
                trip.getId(),
                trip.getStatus(),
                vehicle.getId(),
                vehicle.getVehicleType().getName(),
                vehicle.getUniqueSerial(),
                hub.getId(),
                hub.getName(),
                trip.getStartedAt(),
                trip.getEndedAt(),
                deposit,
                overtime,
                deposit.add(overtime));
    }
}
