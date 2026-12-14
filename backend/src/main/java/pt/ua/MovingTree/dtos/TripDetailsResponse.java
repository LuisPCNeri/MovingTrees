package pt.ua.MovingTree.dtos;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import pt.ua.MovingTree.entities.Trip;
import pt.ua.MovingTree.enums.TripStatus;

public record TripDetailsResponse(
        Long id,
        TripStatus status,
        Long reservationId,
        Long vehicleId,
        String vehicleCode,
        Long userId,
        Long originHubId,
        Long endHubId,
        Instant startedAt,
        Instant endedAt,
        Long durationSeconds,
        BigDecimal distanceKm) {
    public static TripDetailsResponse from(Trip trip, Duration duration) {
        return new TripDetailsResponse(
                trip.getId(),
                trip.getStatus(),
                trip.getReservation().getId(),
                trip.getVehicle().getId(),
                trip.getVehicle().getUniqueSerial(),
                trip.getUser().getId(),
                trip.getOriginHub().getId(),
                trip.getEndHub() == null ? null : trip.getEndHub().getId(),
                trip.getStartedAt(),
                trip.getEndedAt(),
                duration.getSeconds(),
                trip.getDistanceKm());
    }
}
