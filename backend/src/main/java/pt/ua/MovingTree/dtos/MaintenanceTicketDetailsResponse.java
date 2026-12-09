package pt.ua.MovingTree.dtos;

import java.util.List;
import java.util.ArrayList;
import java.util.Comparator;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.entities.MaintenanceTicketEvent;
import pt.ua.MovingTree.entities.MaintenanceTicketTelemetryEvent;

public record MaintenanceTicketDetailsResponse(
        MaintenanceTicketResponse ticket,
        List<MaintenanceTicketEventResponse> history) {

    public MaintenanceTicketDetailsResponse {
        history = List.copyOf(history);
    }

    public static MaintenanceTicketDetailsResponse from(
            MaintenanceTicket ticket, List<MaintenanceTicketEvent> history) {
        return from(ticket, history, List.of());
    }

    public static MaintenanceTicketDetailsResponse from(
            MaintenanceTicket ticket,
            List<MaintenanceTicketEvent> history,
            List<MaintenanceTicketTelemetryEvent> telemetryEvents) {
        List<MaintenanceTicketEventResponse> combinedHistory = new ArrayList<>();
        history.stream().map(MaintenanceTicketEventResponse::from).forEach(combinedHistory::add);
        telemetryEvents.stream().map(MaintenanceTicketEventResponse::from).forEach(combinedHistory::add);
        combinedHistory.sort(Comparator
                .comparing(MaintenanceTicketEventResponse::occurredAt)
                .thenComparing(event -> event.eventType().name())
                .thenComparing(MaintenanceTicketEventResponse::id));
        return new MaintenanceTicketDetailsResponse(
                MaintenanceTicketResponse.from(ticket),
                combinedHistory);
    }
}
