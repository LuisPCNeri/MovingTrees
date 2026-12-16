package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.MovingTree.dtos.TechnicianTicketResponse;
import pt.ua.MovingTree.entities.Hub;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.MaintenanceTicketSeverity;
import pt.ua.MovingTree.enums.MaintenanceTicketSource;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;
import pt.ua.MovingTree.repositories.MaintenanceTicketRepository;
import pt.ua.MovingTree.security.CallerGuard;

@DisplayName("Technician maintenance queue")
class TechnicianTicketQueryServiceTest {
    private static final long MUNICIPALITY_ID = 17L;
    private static final long TECHNICIAN_ID = 31L;
    private static final Instant BASE_DEADLINE = Instant.parse("2030-01-01T10:00:00Z");

    private final MaintenanceTicketRepository ticketRepository = mock(MaintenanceTicketRepository.class);
    private final CallerGuard callerGuard = mock(CallerGuard.class);
    private final TechnicianTicketQueryService service =
            new TechnicianTicketQueryService(ticketRepository, callerGuard);

    @Test
    @DisplayName("Sorts open assigned tickets by urgency, then deadline and id")
    void sortsByUrgencyThenDeadline() {
        MaintenanceTicket low =
                ticket(1L, "low", MaintenanceTicketSeverity.LOW, BASE_DEADLINE.plusSeconds(1));
        MaintenanceTicket medium =
                ticket(2L, "medium", MaintenanceTicketSeverity.MEDIUM, BASE_DEADLINE.plusSeconds(2));
        MaintenanceTicket highLate =
                ticket(3L, "high-late", MaintenanceTicketSeverity.HIGH, BASE_DEADLINE.plusSeconds(3));
        MaintenanceTicket highEarly =
                ticket(4L, "high-early", MaintenanceTicketSeverity.HIGH, BASE_DEADLINE.plusSeconds(2));
        MaintenanceTicket criticalFive =
                ticket(5L, "critical-five", MaintenanceTicketSeverity.CRITICAL, BASE_DEADLINE.plusSeconds(4));
        MaintenanceTicket criticalSix =
                ticket(6L, "critical-six", MaintenanceTicketSeverity.CRITICAL, BASE_DEADLINE.plusSeconds(4));
        when(callerGuard.requireFieldTechnician()).thenReturn(new CallerGuard.CallerIdentity(
                MUNICIPALITY_ID, AppUserRole.FIELD_TECHNICIAN, TECHNICIAN_ID));
        when(ticketRepository.findAllByAssignee_IdAndMunicipality_IdAndStatusNot(
                        TECHNICIAN_ID, MUNICIPALITY_ID, MaintenanceTicketStatus.CLOSED))
                .thenReturn(List.of(low, medium, highLate, highEarly, criticalFive, criticalSix));

        List<TechnicianTicketResponse> result = service.listMyTickets();

        assertEquals(
                List.of("critical-five", "critical-six", "high-early", "high-late", "medium", "low"),
                result.stream().map(TechnicianTicketResponse::type).toList());
        verify(ticketRepository).findAllByAssignee_IdAndMunicipality_IdAndStatusNot(
                TECHNICIAN_ID, MUNICIPALITY_ID, MaintenanceTicketStatus.CLOSED);
    }

    @Test
    @DisplayName("Excludes closed tickets from the technician queue")
    void excludesClosedTickets() {
        MaintenanceTicket closed =
                ticket(7L, "closed", MaintenanceTicketSeverity.CRITICAL, BASE_DEADLINE);
        closed.advanceTo(MaintenanceTicketStatus.CLOSED, BASE_DEADLINE);
        when(callerGuard.requireFieldTechnician()).thenReturn(new CallerGuard.CallerIdentity(
                MUNICIPALITY_ID, AppUserRole.FIELD_TECHNICIAN, TECHNICIAN_ID));
        when(ticketRepository.findAllByAssignee_IdAndMunicipality_IdAndStatusNot(
                        TECHNICIAN_ID, MUNICIPALITY_ID, MaintenanceTicketStatus.CLOSED))
                .thenReturn(List.of(closed));

        assertEquals(List.of(), service.listMyTickets());
    }

    @Test
    @DisplayName("Maps fault, vehicle and hub location into the ticket summary")
    void mapsTicketDetails() {
        MaintenanceTicket ticket =
                ticket(9L, "brake_failure", MaintenanceTicketSeverity.HIGH, BASE_DEADLINE);
        when(callerGuard.requireFieldTechnician()).thenReturn(new CallerGuard.CallerIdentity(
                MUNICIPALITY_ID, AppUserRole.FIELD_TECHNICIAN, TECHNICIAN_ID));
        when(ticketRepository.findAllByAssignee_IdAndMunicipality_IdAndStatusNot(
                        TECHNICIAN_ID, MUNICIPALITY_ID, MaintenanceTicketStatus.CLOSED))
                .thenReturn(List.of(ticket));

        TechnicianTicketResponse response = service.listMyTickets().getFirst();

        assertEquals(9L, response.id());
        assertEquals("brake_failure", response.type());
        assertEquals(1009L, response.vehicleId());
        assertEquals("brake_failure-serial", response.vehicleSerial());
        assertEquals(2009L, response.hubId());
        assertEquals("brake_failure-hub", response.hubName());
    }

    private MaintenanceTicket ticket(
            long id, String type, MaintenanceTicketSeverity severity, Instant deadline) {
        Vehicle vehicle = mock(Vehicle.class);
        when(vehicle.getId()).thenReturn(1000L + id);
        when(vehicle.getUniqueSerial()).thenReturn(type + "-serial");
        Hub hub = mock(Hub.class);
        when(hub.getId()).thenReturn(2000L + id);
        when(hub.getName()).thenReturn(type + "-hub");
        when(vehicle.getHub()).thenReturn(hub);
        when(vehicle.getMunicipality()).thenReturn(mock(Municipality.class));
        MaintenanceTicket ticket = new MaintenanceTicket(
                vehicle, type, severity, deadline, MaintenanceTicketSource.MANUAL);
        ReflectionTestUtils.setField(ticket, "id", id);
        return ticket;
    }
}
