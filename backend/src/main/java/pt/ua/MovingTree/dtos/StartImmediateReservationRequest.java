package pt.ua.MovingTree.dtos;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record StartImmediateReservationRequest(
        @NotNull @Positive Long vehicleId,
        @NotNull @Positive Integer durationMinutes) {
}
