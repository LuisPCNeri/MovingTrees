package pt.ua.MovingTree.dtos;

import java.time.Instant;
import pt.ua.MovingTree.entities.MaintenanceTicketEvent;
import pt.ua.MovingTree.enums.MaintenanceTicketEventType;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;

public record MaintenanceTicketEventResponse(
        Long id,
        MaintenanceTicketEventType eventType,
        Long actorId,
        String actorName,
        MaintenanceTicketStatus previousStatus,
        MaintenanceTicketStatus newStatus,
        Long previousAssigneeId,
        Long newAssigneeId,
        Instant occurredAt) {

    public static MaintenanceTicketEventResponse from(MaintenanceTicketEvent event) {
        return new MaintenanceTicketEventResponse(
                event.getId(),
                event.getEventType(),
                event.getActor() == null ? null : event.getActor().getId(),
                event.getActor() == null ? null : event.getActor().getName(),
                event.getPreviousStatus(),
                event.getNewStatus(),
                event.getPreviousAssignee() == null ? null : event.getPreviousAssignee().getId(),
                event.getNewAssignee() == null ? null : event.getNewAssignee().getId(),
                event.getOccurredAt());
    }
}
