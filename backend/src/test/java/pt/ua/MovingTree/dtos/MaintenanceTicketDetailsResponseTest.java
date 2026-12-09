package pt.ua.MovingTree.dtos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.entities.MaintenanceTicketEvent;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.enums.MaintenanceTicketEventType;
import pt.ua.MovingTree.enums.MaintenanceTicketSeverity;
import pt.ua.MovingTree.enums.MaintenanceTicketSource;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;

@DisplayName("Maintenance ticket details response mapping")
class MaintenanceTicketDetailsResponseTest {
    @Test
    @DisplayName("Maps ticket details and ordered history into the response")
    void mapsTicketAndHistory() {
        MaintenanceTicket ticket = mock(MaintenanceTicket.class);
        MaintenanceTicketEvent event = mock(MaintenanceTicketEvent.class);
        AppUser actor = mock(AppUser.class);
        Vehicle vehicle = mock(Vehicle.class);
        Instant occurredAt = Instant.parse("2030-01-01T10:00:00Z");
        when(ticket.getId()).thenReturn(42L);
        when(ticket.getVehicle()).thenReturn(vehicle);
        when(vehicle.getId()).thenReturn(17L);
        when(vehicle.getUniqueSerial()).thenReturn("MT-001");
        when(ticket.getType()).thenReturn("brake_failure");
        when(ticket.getSeverity()).thenReturn(MaintenanceTicketSeverity.HIGH);
        when(ticket.getStatus()).thenReturn(MaintenanceTicketStatus.OPEN);
        when(ticket.getSource()).thenReturn(MaintenanceTicketSource.MANUAL);
        when(ticket.getDeadline()).thenReturn(occurredAt.plusSeconds(28_800));
        when(event.getId()).thenReturn(51L);
        when(event.getEventType()).thenReturn(MaintenanceTicketEventType.CREATED);
        when(event.getActor()).thenReturn(actor);
        when(actor.getId()).thenReturn(23L);
        when(actor.getName()).thenReturn("André");
        when(event.getNewStatus()).thenReturn(MaintenanceTicketStatus.OPEN);
        when(event.getOccurredAt()).thenReturn(occurredAt);

        var response = MaintenanceTicketDetailsResponse.from(ticket, List.of(event));

        assertEquals(42L, response.ticket().id());
        assertEquals(MaintenanceTicketStatus.OPEN, response.ticket().status());
        assertEquals(1, response.history().size());
        assertEquals("André", response.history().getFirst().actorName());
        assertEquals(occurredAt, response.history().getFirst().occurredAt());
    }
}
