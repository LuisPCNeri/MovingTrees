package pt.ua.MovingTree.dtos;

import java.time.Instant;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;

public record MaintenanceTicketResponse(
        Long id,
        Long vehicleId,
        String vehicleSerial,
        String type,
        String severity,
        Instant deadline,
        Long assigneeId,
        MaintenanceTicketStatus status,
        String source,
        Instant startedAt,
        Instant resolvedAt,
        Instant closedAt,
        Instant createdAt,
        String description,
        Long reporterId,
        String reporterName) {

    public static MaintenanceTicketResponse from(MaintenanceTicket ticket) {
        return new MaintenanceTicketResponse(
                ticket.getId(),
                ticket.getVehicle().getId(),
                ticket.getVehicle().getUniqueSerial(),
                ticket.getType(),
                ticket.getSeverity().name(),
                ticket.getDeadline(),
                ticket.getAssignee() == null ? null : ticket.getAssignee().getId(),
                ticket.getStatus(),
                ticket.getSource().name(),
                ticket.getStartedAt(),
                ticket.getResolvedAt(),
                ticket.getClosedAt(),
                ticket.getCreatedAt(),
                ticket.getDescription(),
                ticket.getReporter() == null ? null : ticket.getReporter().getId(),
                ticket.getReporter() == null ? null : ticket.getReporter().getName());
    }

    public MaintenanceTicketResponse(
            Long id,
            Long vehicleId,
            String vehicleSerial,
            String type,
            String severity,
            Instant deadline,
            Long assigneeId,
            MaintenanceTicketStatus status,
            String source,
            Instant startedAt,
            Instant resolvedAt,
            Instant closedAt,
            Instant createdAt) {
        this(id, vehicleId, vehicleSerial, type, severity, deadline, assigneeId, status, source,
                startedAt, resolvedAt, closedAt, createdAt, null, null, null);
    }
}
