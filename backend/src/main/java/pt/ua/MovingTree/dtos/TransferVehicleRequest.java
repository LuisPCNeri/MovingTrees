package pt.ua.MovingTree.dtos;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record TransferVehicleRequest(@NotNull @Positive Long targetHubId) {
}
