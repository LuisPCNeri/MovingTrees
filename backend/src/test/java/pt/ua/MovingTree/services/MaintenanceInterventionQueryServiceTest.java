package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import pt.ua.MovingTree.dtos.MaintenanceInterventionResponse;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.entities.MaintenanceTicketIntervention;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.AppUserStatus;
import pt.ua.MovingTree.enums.MaintenanceInterventionType;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.repositories.MaintenanceTicketInterventionRepository;
import pt.ua.MovingTree.repositories.MaintenanceTicketRepository;
import pt.ua.MovingTree.security.CallerContext;

@DisplayName("Maintenance intervention queries")
class MaintenanceInterventionQueryServiceTest {
    private static final Long MUNICIPALITY_ID = 7L;
    private static final Long USER_ID = 23L;

    private final MaintenanceTicketRepository ticketRepository = mock(MaintenanceTicketRepository.class);
    private final MaintenanceTicketInterventionRepository interventionRepository =
            mock(MaintenanceTicketInterventionRepository.class);
    private final AppUserRepository userRepository = mock(AppUserRepository.class);
    private final CallerContext callerContext = mock(CallerContext.class);
    private final MaintenanceInterventionQueryService service = new MaintenanceInterventionQueryService(
            ticketRepository, interventionRepository, userRepository, callerContext);

    @Test
    @DisplayName("Orders interventions by performed time and then id")
    void ordersInterventionsByTimeAndId() {
        AppUser operator = user(USER_ID, AppUserRole.FLEET_OPERATOR);
        MaintenanceTicket ticket = mock(MaintenanceTicket.class);
        Vehicle vehicle = mock(Vehicle.class);
        when(callerContext.municipalityId()).thenReturn(MUNICIPALITY_ID);
        when(callerContext.userId()).thenReturn(USER_ID);
        when(callerContext.role()).thenReturn(AppUserRole.FLEET_OPERATOR);
        when(userRepository.findByMunicipality_IdAndId(MUNICIPALITY_ID, USER_ID))
                .thenReturn(java.util.Optional.of(operator));
        when(ticketRepository.findByIdAndMunicipality_Id(42L, MUNICIPALITY_ID))
                .thenReturn(java.util.Optional.of(ticket));
        when(vehicle.getId()).thenReturn(10L);
        Instant first = Instant.parse("2030-01-01T12:00:00Z");
        Instant second = Instant.parse("2030-01-01T13:00:00Z");
        MaintenanceTicketIntervention later = intervention(2L, second, ticket, vehicle, operator);
        MaintenanceTicketIntervention firstById = intervention(1L, first, ticket, vehicle, operator);
        MaintenanceTicketIntervention secondById = intervention(3L, first, ticket, vehicle, operator);
        when(interventionRepository.findByTicket_IdOrderByPerformedAtAscIdAsc(42L))
                .thenReturn(List.of(later, secondById, firstById));

        List<MaintenanceInterventionResponse> response = service.list(42L);

        assertEquals(List.of(1L, 3L, 2L),
                response.stream().map(MaintenanceInterventionResponse::id).toList());
        verify(interventionRepository).findByTicket_IdOrderByPerformedAtAscIdAsc(42L);
    }

    @Test
    @DisplayName("Rejects a technician who is not assigned to the ticket")
    void rejectsUnassignedTechnician() {
        AppUser technician = user(USER_ID, AppUserRole.FIELD_TECHNICIAN);
        AppUser otherTechnician = user(99L, AppUserRole.FIELD_TECHNICIAN);
        MaintenanceTicket ticket = mock(MaintenanceTicket.class);
        when(callerContext.municipalityId()).thenReturn(MUNICIPALITY_ID);
        when(callerContext.userId()).thenReturn(USER_ID);
        when(callerContext.role()).thenReturn(AppUserRole.FIELD_TECHNICIAN);
        when(userRepository.findByMunicipality_IdAndId(MUNICIPALITY_ID, USER_ID))
                .thenReturn(java.util.Optional.of(technician));
        when(ticketRepository.findByIdAndMunicipality_Id(42L, MUNICIPALITY_ID))
                .thenReturn(java.util.Optional.of(ticket));
        when(ticket.getAssignee()).thenReturn(otherTechnician);

        assertThrows(ForbiddenOperationException.class, () -> service.list(42L));

        verifyNoInteractions(interventionRepository);
    }

    private AppUser user(Long id, AppUserRole role) {
        AppUser user = mock(AppUser.class);
        when(user.getId()).thenReturn(id);
        when(user.getRole()).thenReturn(role);
        when(user.getStatus()).thenReturn(AppUserStatus.ACTIVE);
        return user;
    }

    private MaintenanceTicketIntervention intervention(
            Long id, Instant performedAt, MaintenanceTicket ticket, Vehicle vehicle, AppUser performedBy) {
        MaintenanceTicketIntervention intervention = mock(MaintenanceTicketIntervention.class);
        when(intervention.getId()).thenReturn(id);
        when(intervention.getTicket()).thenReturn(ticket);
        when(intervention.getVehicle()).thenReturn(vehicle);
        when(intervention.getType()).thenReturn(MaintenanceInterventionType.INSPECTION);
        when(intervention.getPerformedBy()).thenReturn(performedBy);
        when(intervention.getPerformedAt()).thenReturn(performedAt);
        return intervention;
    }
}
