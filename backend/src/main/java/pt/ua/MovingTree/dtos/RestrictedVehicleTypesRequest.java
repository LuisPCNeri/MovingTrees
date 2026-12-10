package pt.ua.MovingTree.dtos;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.List;

public record RestrictedVehicleTypesRequest(
        @NotNull @Positive Long teamId,
        @NotNull @NotEmpty List<@NotNull @Positive Long> vehicleTypeIds) {
}
