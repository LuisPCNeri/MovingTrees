package pt.ua.MovingTree.dtos;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Instant;

public record CreateReservationRequest(
        @NotNull @Positive Long vehicleId,
        @NotNull Instant startAt,
        @NotNull Instant endAt) {
}
