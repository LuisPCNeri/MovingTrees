package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import pt.ua.MovingTree.dtos.CreateMaintenanceTicketRequest;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.enums.MaintenanceTicketEventType;
import pt.ua.MovingTree.enums.MaintenanceTicketSeverity;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;
import pt.ua.MovingTree.enums.MaintenanceTicketType;
import pt.ua.MovingTree.exceptions.VehicleNotFoundException;
import pt.ua.MovingTree.repositories.MaintenanceTicketRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;

@DisplayName("Maintenance ticket creation")
class MaintenanceTicketCreationServiceTest {
    private static final long MUNICIPALITY_ID = 17L;
    private static final long VEHICLE_ID = 31L;
    private static final Instant DEADLINE = Instant.parse("2030-01-01T18:00:00Z");

    private final MaintenanceTicketRepository ticketRepository = mock(MaintenanceTicketRepository.class);
    private final VehicleRepository vehicleRepository = mock(VehicleRepository.class);
    private final MaintenanceDeadlineService deadlineService = mock(MaintenanceDeadlineService.class);
    private final MaintenanceTicketHistoryService historyService = mock(MaintenanceTicketHistoryService.class);
    private final MaintenanceTicketOperatorAccessService operatorAccessService =
            mock(MaintenanceTicketOperatorAccessService.class);
    private final EntityManager entityManager = mock(EntityManager.class);

    private MaintenanceTicketCreationService service;
    private Vehicle vehicle;
    private AppUser operator;

    @BeforeEach
    void setUp() {
        service = new MaintenanceTicketCreationService(
                ticketRepository,
                vehicleRepository,
                deadlineService,
                historyService,
                operatorAccessService,
                entityManager);
        vehicle = mock(Vehicle.class);
        operator = mock(AppUser.class);
        when(operatorAccessService.requireOperator())
                .thenReturn(new MaintenanceTicketOperatorAccessService.Operator(MUNICIPALITY_ID, operator));
        when(vehicle.getId()).thenReturn(VEHICLE_ID);
        when(vehicle.getMunicipality()).thenReturn(mock(Municipality.class));
        when(vehicle.getUniqueSerial()).thenReturn("MT-001");
        when(vehicleRepository.findByIdAndMunicipality_IdAndDeletedFalse(VEHICLE_ID, MUNICIPALITY_ID))
                .thenReturn(Optional.of(vehicle));
        when(deadlineService.deadlineFor(MUNICIPALITY_ID, MaintenanceTicketSeverity.HIGH)).thenReturn(DEADLINE);
        when(ticketRepository.saveAndFlush(any(MaintenanceTicket.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    @DisplayName("Creates an open ticket with the severity deadline")
    void createsOpenTicketWithDeadline() {
        var response = service.create(request());

        assertEquals(MaintenanceTicketStatus.OPEN, response.status());
        assertEquals(DEADLINE, response.deadline());
        assertEquals("brake_failure", response.type());
        verify(ticketRepository).saveAndFlush(any(MaintenanceTicket.class));
        verify(historyService).record(
                any(MaintenanceTicket.class),
                org.mockito.ArgumentMatchers.eq(MaintenanceTicketEventType.CREATED),
                org.mockito.ArgumentMatchers.eq(operator),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.eq(MaintenanceTicketStatus.OPEN),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.isNull());
    }

    @Test
    @DisplayName("Rejects creating a ticket for a vehicle outside the operator's municipality")
    void rejectsVehicleOutsideMunicipality() {
        when(vehicleRepository.findByIdAndMunicipality_IdAndDeletedFalse(VEHICLE_ID, MUNICIPALITY_ID))
                .thenReturn(Optional.empty());

        assertThrows(VehicleNotFoundException.class, () -> service.create(request()));
    }

    private CreateMaintenanceTicketRequest request() {
        return new CreateMaintenanceTicketRequest(VEHICLE_ID, MaintenanceTicketType.BRAKE_FAILURE.code(),
                MaintenanceTicketSeverity.HIGH);
    }
}
