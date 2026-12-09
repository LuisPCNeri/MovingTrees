package pt.ua.MovingTree.dtos;

import java.util.List;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.entities.MaintenanceTicketEvent;

public record MaintenanceTicketDetailsResponse(
        MaintenanceTicketResponse ticket,
        List<MaintenanceTicketEventResponse> history) {

    public MaintenanceTicketDetailsResponse {
        history = List.copyOf(history);
    }

    public static MaintenanceTicketDetailsResponse from(
            MaintenanceTicket ticket, List<MaintenanceTicketEvent> history) {
        return new MaintenanceTicketDetailsResponse(
                MaintenanceTicketResponse.from(ticket),
                history.stream().map(MaintenanceTicketEventResponse::from).toList());
    }
}
