package pt.ua.MovingTree.dtos;

import jakarta.validation.constraints.NotNull;

public record AssignMaintenanceTicketRequest(@NotNull Long technicianId) {
}
