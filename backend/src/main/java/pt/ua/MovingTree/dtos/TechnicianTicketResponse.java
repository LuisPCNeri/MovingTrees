package pt.ua.MovingTree.dtos;

import java.time.Instant;
import pt.ua.MovingTree.entities.Hub;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.enums.MaintenanceTicketSeverity;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;

public record TechnicianTicketResponse(
        Long id,
        String type,
        MaintenanceTicketSeverity severity,
        Instant deadline,
        MaintenanceTicketStatus status,
        Long vehicleId,
        String vehicleSerial,
        Long hubId,
        String hubName) {

    public static TechnicianTicketResponse from(MaintenanceTicket ticket) {
        Hub hub = ticket.getVehicle().getHub();
        return new TechnicianTicketResponse(
                ticket.getId(),
                ticket.getType(),
                ticket.getSeverity(),
                ticket.getDeadline(),
                ticket.getStatus(),
                ticket.getVehicle().getId(),
                ticket.getVehicle().getUniqueSerial(),
                hub == null ? null : hub.getId(),
                hub == null ? null : hub.getName());
    }
}
