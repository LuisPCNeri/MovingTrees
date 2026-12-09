package pt.ua.MovingTree.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import pt.ua.MovingTree.enums.MaintenanceTicketSeverity;

public record CreateMaintenanceTicketRequest(
        @NotNull Long vehicleId,
        @NotBlank
                @Pattern(
                        regexp = "motor_overheat|battery_failure|gps_failure|brake_failure|lock_failure",
                        message = "must be a supported fault type")
                String type,
        @NotNull MaintenanceTicketSeverity severity) {
}
