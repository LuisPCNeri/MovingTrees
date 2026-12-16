package pt.ua.MovingTree.dtos;

import jakarta.validation.constraints.NotNull;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;

public record AdvanceMaintenanceTicketStatusRequest(@NotNull MaintenanceTicketStatus status) {
}
