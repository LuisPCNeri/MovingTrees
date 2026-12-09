package pt.ua.MovingTree.dtos;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CreateRecommendationRequest(
        @NotNull @Positive Long hubId,
        @NotNull @Positive Integer loadKg,
        @NotNull @Positive Integer distanceKm) {
}
