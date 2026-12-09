package pt.ua.MovingTree.dtos;

import java.time.Instant;
import pt.ua.MovingTree.entities.MaintenanceTicketEvent;
import pt.ua.MovingTree.entities.MaintenanceTicketTelemetryEvent;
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
        Instant occurredAt,
        Long telemetryEventId,
        String telemetryEventType,
        Instant telemetryEventTime,
        String faultType,
        String faultSeverity) {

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
                event.getOccurredAt(),
                null,
                null,
                null,
                null,
                null);
    }

    public static MaintenanceTicketEventResponse from(MaintenanceTicketTelemetryEvent event) {
        return new MaintenanceTicketEventResponse(
                event.getId(),
                MaintenanceTicketEventType.TELEMETRY_LINKED,
                null,
                null,
                null,
                null,
                null,
                null,
                event.getLinkedAt(),
                event.getTelemetryEventId(),
                "FAULT",
                event.getTelemetryEventTime(),
                event.getFaultType(),
                event.getFaultSeverity().name().toLowerCase(java.util.Locale.ROOT));
    }

    public MaintenanceTicketEventResponse(
            Long id,
            MaintenanceTicketEventType eventType,
            Long actorId,
            String actorName,
            MaintenanceTicketStatus previousStatus,
            MaintenanceTicketStatus newStatus,
            Long previousAssigneeId,
            Long newAssigneeId,
            Instant occurredAt) {
        this(id, eventType, actorId, actorName, previousStatus, newStatus, previousAssigneeId,
                newAssigneeId, occurredAt, null, null, null, null, null);
    }
}
