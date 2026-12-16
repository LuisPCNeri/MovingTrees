package pt.ua.MovingTree.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import pt.ua.MovingTree.enums.VehicleStatus;

public record UpdateVehicleRequest(
        @NotBlank @Size(max = 100) String uniqueSerial,
        @NotNull @Positive Long vehicleTypeId,
        @NotNull @Positive Long hubId,
        @NotNull VehicleStatus status) {
}
