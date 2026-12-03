package pt.ua.MovingTree.dtos;

import jakarta.validation.constraints.NotNull;

public record UpdateVehicleActivationRequest(@NotNull Boolean active) {
}
