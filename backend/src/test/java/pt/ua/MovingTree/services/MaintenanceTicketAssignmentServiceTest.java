package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import pt.ua.MovingTree.dtos.AssignMaintenanceTicketRequest;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.AppUserStatus;
import pt.ua.MovingTree.enums.MaintenanceTicketEventType;
import pt.ua.MovingTree.enums.MaintenanceTicketSeverity;
import pt.ua.MovingTree.enums.MaintenanceTicketSource;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;
import pt.ua.MovingTree.exceptions.MaintenanceTicketConflictException;
import pt.ua.MovingTree.exceptions.TechnicianNotFoundException;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.repositories.MaintenanceTicketRepository;

@DisplayName("Maintenance ticket assignment")
class MaintenanceTicketAssignmentServiceTest {
    private static final long MUNICIPALITY_ID = 17L;
    private static final long TICKET_ID = 42L;
    private static final long TECHNICIAN_ID = 31L;
    private static final Instant DEADLINE = Instant.parse("2030-01-01T18:00:00Z");

    private final MaintenanceTicketRepository ticketRepository = mock(MaintenanceTicketRepository.class);
    private final AppUserRepository userRepository = mock(AppUserRepository.class);
    private final MaintenanceTicketHistoryService historyService = mock(MaintenanceTicketHistoryService.class);
    private final MaintenanceTicketOperatorAccessService operatorAccess = mock(MaintenanceTicketOperatorAccessService.class);

    private MaintenanceTicketAssignmentService service;
    private MaintenanceTicket ticket;
    private AppUser operator;
    private AppUser technician;

    @BeforeEach
    void setUp() {
        service = new MaintenanceTicketAssignmentService(
                ticketRepository, userRepository, historyService, operatorAccess);
        operator = mock(AppUser.class);
        technician = mock(AppUser.class);
        Vehicle vehicle = mock(Vehicle.class);
        when(vehicle.getId()).thenReturn(10L);
        when(vehicle.getUniqueSerial()).thenReturn("MT-001");
        when(vehicle.getMunicipality()).thenReturn(mock(Municipality.class));
        ticket = new MaintenanceTicket(
                vehicle, "brake_failure", MaintenanceTicketSeverity.HIGH, DEADLINE, MaintenanceTicketSource.MANUAL);
        when(operatorAccess.requireOperator())
                .thenReturn(new MaintenanceTicketOperatorAccessService.Operator(MUNICIPALITY_ID, operator));
        when(ticketRepository.findByIdAndMunicipality_Id(TICKET_ID, MUNICIPALITY_ID))
                .thenReturn(Optional.of(ticket));
        when(ticketRepository.save(any(MaintenanceTicket.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(userRepository.findByMunicipality_IdAndId(MUNICIPALITY_ID, TECHNICIAN_ID))
                .thenReturn(Optional.of(technician));
        when(technician.getId()).thenReturn(TECHNICIAN_ID);
        when(technician.getRole()).thenReturn(AppUserRole.FIELD_TECHNICIAN);
        when(technician.getStatus()).thenReturn(AppUserStatus.ACTIVE);
    }

    @Test
    @DisplayName("Rejects assigning a technician from another municipality")
    void rejectsTechnicianOutsideMunicipality() {
        when(userRepository.findByMunicipality_IdAndId(MUNICIPALITY_ID, TECHNICIAN_ID))
                .thenReturn(Optional.empty());

        assertThrows(TechnicianNotFoundException.class,
                () -> service.assign(TICKET_ID, new AssignMaintenanceTicketRequest(TECHNICIAN_ID)));
        verify(historyService, never()).record(
                any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("Rejects assigning a closed ticket")
    void rejectsClosedTicket() {
        ticket.advanceTo(MaintenanceTicketStatus.IN_PROGRESS, Instant.parse("2030-01-01T11:00:00Z"));
        ticket.advanceTo(MaintenanceTicketStatus.RESOLVED, Instant.parse("2030-01-01T12:00:00Z"));
        ticket.advanceTo(MaintenanceTicketStatus.CLOSED, Instant.parse("2030-01-01T13:00:00Z"));

        assertThrows(MaintenanceTicketConflictException.class,
                () -> service.assign(TICKET_ID, new AssignMaintenanceTicketRequest(TECHNICIAN_ID)));
        verify(userRepository, never()).findByMunicipality_IdAndId(MUNICIPALITY_ID, TECHNICIAN_ID);
    }

    @Test
    @DisplayName("Records the technician assignment in ticket history")
    void recordsAssignmentHistory() {
        var response = service.assign(TICKET_ID, new AssignMaintenanceTicketRequest(TECHNICIAN_ID));

        assertEquals(TECHNICIAN_ID, response.assigneeId());
        verify(historyService).record(
                eq(ticket),
                eq(MaintenanceTicketEventType.ASSIGNED),
                eq(operator),
                eq(null),
                eq(null),
                eq(null),
                eq(technician));
    }
}
