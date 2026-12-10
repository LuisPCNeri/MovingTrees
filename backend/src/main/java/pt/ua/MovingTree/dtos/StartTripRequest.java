package pt.ua.MovingTree.dtos;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record StartTripRequest(@NotNull @Positive Long reservationId) {
}
