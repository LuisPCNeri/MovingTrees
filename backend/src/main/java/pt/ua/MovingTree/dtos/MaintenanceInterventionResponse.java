package pt.ua.MovingTree.dtos;

import java.time.Instant;
import pt.ua.MovingTree.entities.MaintenanceTicketIntervention;
import pt.ua.MovingTree.enums.MaintenanceInterventionType;

public record MaintenanceInterventionResponse(
        Long id,
        Long ticketId,
        Long vehicleId,
        MaintenanceInterventionType type,
        String notes,
        Long performedById,
        String performedByName,
        Instant performedAt) {

    public static MaintenanceInterventionResponse from(MaintenanceTicketIntervention intervention) {
        return new MaintenanceInterventionResponse(
                intervention.getId(),
                intervention.getTicket().getId(),
                intervention.getVehicle().getId(),
                intervention.getType(),
                intervention.getNotes(),
                intervention.getPerformedBy().getId(),
                intervention.getPerformedBy().getName(),
                intervention.getPerformedAt());
    }
}
