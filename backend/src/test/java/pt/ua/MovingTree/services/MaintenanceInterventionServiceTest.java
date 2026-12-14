package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import pt.ua.MovingTree.dtos.RecordMaintenanceInterventionRequest;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.entities.MaintenanceTicketIntervention;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.AppUserStatus;
import pt.ua.MovingTree.enums.MaintenanceInterventionType;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.InvalidMaintenanceTicketException;
import pt.ua.MovingTree.exceptions.MaintenanceTicketConflictException;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.repositories.MaintenanceTicketInterventionRepository;
import pt.ua.MovingTree.repositories.MaintenanceTicketRepository;
import pt.ua.MovingTree.security.CallerGuard;

@DisplayName("Maintenance interventions")
class MaintenanceInterventionServiceTest {
    private static final Instant NOW = Instant.parse("2030-01-01T10:00:00Z");
    private static final Long MUNICIPALITY_ID = 7L;
    private static final Long TECHNICIAN_ID = 23L;

    private final MaintenanceTicketRepository ticketRepository = mock(MaintenanceTicketRepository.class);
    private final MaintenanceTicketInterventionRepository interventionRepository =
            mock(MaintenanceTicketInterventionRepository.class);
    private final AppUserRepository userRepository = mock(AppUserRepository.class);
    private final CallerGuard callerGuard = mock(CallerGuard.class);
    private final MaintenanceInterventionService service = new MaintenanceInterventionService(
            ticketRepository,
            interventionRepository,
            userRepository,
            callerGuard,
            Clock.fixed(NOW, ZoneOffset.UTC));

    private final AppUser technician = mock(AppUser.class);
    private final MaintenanceTicket ticket = mock(MaintenanceTicket.class);
    private final Vehicle vehicle = mock(Vehicle.class);
    private final Municipality municipality = mock(Municipality.class);

    @BeforeEach
    void setUp() {
        when(callerGuard.requireFieldTechnician()).thenReturn(new CallerGuard.CallerIdentity(
                MUNICIPALITY_ID, AppUserRole.FIELD_TECHNICIAN, TECHNICIAN_ID));
        when(technician.getId()).thenReturn(TECHNICIAN_ID);
        when(technician.getName()).thenReturn("Paulo Worker");
        when(technician.getRole()).thenReturn(AppUserRole.FIELD_TECHNICIAN);
        when(technician.getStatus()).thenReturn(AppUserStatus.ACTIVE);
        when(userRepository.findByMunicipality_IdAndId(MUNICIPALITY_ID, TECHNICIAN_ID))
                .thenReturn(Optional.of(technician));
        when(ticket.getMunicipality()).thenReturn(municipality);
        when(ticket.getVehicle()).thenReturn(vehicle);
        when(vehicle.getId()).thenReturn(10L);
        when(ticket.getAssignee()).thenReturn(technician);
        when(ticket.getStatus()).thenReturn(MaintenanceTicketStatus.OPEN);
        when(ticketRepository.findByIdAndMunicipality_Id(42L, MUNICIPALITY_ID))
                .thenReturn(Optional.of(ticket));
        when(interventionRepository.save(any(MaintenanceTicketIntervention.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @ParameterizedTest
    @EnumSource(MaintenanceInterventionType.class)
    @DisplayName("Records every supported intervention type")
    void recordsEveryType(MaintenanceInterventionType type) {
        String notes = type == MaintenanceInterventionType.REPAIR ? "Replaced the brake pad" : " ";

        service.record(42L, new RecordMaintenanceInterventionRequest(type, notes));

        ArgumentCaptor<MaintenanceTicketIntervention> captor =
                ArgumentCaptor.forClass(MaintenanceTicketIntervention.class);
        org.mockito.Mockito.verify(interventionRepository).save(captor.capture());
        MaintenanceTicketIntervention saved = captor.getValue();
        assertEquals(type, saved.getType());
        assertEquals(type == MaintenanceInterventionType.REPAIR ? notes : null, saved.getNotes());
        assertEquals(ticket, saved.getTicket());
        assertEquals(vehicle, saved.getVehicle());
        assertEquals(technician, saved.getPerformedBy());
        assertEquals(NOW, saved.getPerformedAt());
    }

    @Test
    @DisplayName("Rejects a repair without notes")
    void rejectsRepairWithoutNotes() {
        assertThrows(
                InvalidMaintenanceTicketException.class,
                () -> service.record(42L, new RecordMaintenanceInterventionRequest(
                        MaintenanceInterventionType.REPAIR, "  ")));

        verifyNoInteractions(interventionRepository);
    }

    @Test
    @DisplayName("Rejects an intervention on a closed ticket")
    void rejectsClosedTicket() {
        when(ticket.getStatus()).thenReturn(MaintenanceTicketStatus.CLOSED);

        assertThrows(
                MaintenanceTicketConflictException.class,
                () -> service.record(42L, new RecordMaintenanceInterventionRequest(
                        MaintenanceInterventionType.INSPECTION, null)));

        verifyNoInteractions(interventionRepository);
    }

    @Test
    @DisplayName("Rejects a technician who is not assigned to the ticket")
    void rejectsUnassignedTechnician() {
        AppUser otherTechnician = mock(AppUser.class);
        when(otherTechnician.getId()).thenReturn(99L);
        when(ticket.getAssignee()).thenReturn(otherTechnician);

        assertThrows(
                ForbiddenOperationException.class,
                () -> service.record(42L, new RecordMaintenanceInterventionRequest(
                        MaintenanceInterventionType.INSPECTION, null)));

        verifyNoInteractions(interventionRepository);
    }
}
