package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.MovingTree.entities.Hub;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.entities.MaintenanceTicketTelemetryEvent;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.entities.TelemetryEventEntity;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.entities.VehicleType;
import pt.ua.MovingTree.enums.MaintenanceTicketEventType;
import pt.ua.MovingTree.enums.MaintenanceTicketSeverity;
import pt.ua.MovingTree.enums.MaintenanceTicketSource;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;
import pt.ua.MovingTree.enums.TelemetryEventType;
import pt.ua.MovingTree.repositories.MaintenanceTicketRepository;
import pt.ua.MovingTree.repositories.MaintenanceTicketTelemetryEventRepository;

@DisplayName("Automatic maintenance ticket creation")
class AutomaticMaintenanceTicketServiceTest {
    private static final long MUNICIPALITY_ID = 17L;
    private static final Instant EVENT_TIME = Instant.parse("2030-01-01T10:00:00Z");
    private static final Instant DEADLINE = Instant.parse("2030-01-01T12:00:00Z");

    private final MaintenanceTicketRepository ticketRepository = mock(MaintenanceTicketRepository.class);
    private final MaintenanceTicketTelemetryEventRepository linkRepository =
            mock(MaintenanceTicketTelemetryEventRepository.class);
    private final MaintenanceDeadlineService deadlineService = mock(MaintenanceDeadlineService.class);
    private final MaintenanceTicketHistoryService historyService = mock(MaintenanceTicketHistoryService.class);
    private final AutomaticTicketCreatedNotifier notifier = mock(AutomaticTicketCreatedNotifier.class);

    private AutomaticMaintenanceTicketService service;
    private Vehicle vehicle;
    private TelemetryEventEntity event;

    @BeforeEach
    void setUp() {
        service = new AutomaticMaintenanceTicketService(
                ticketRepository,
                linkRepository,
                deadlineService,
                historyService,
                new TelemetryFaultTicketMapper(),
                notifier);
        Municipality municipality = new Municipality("Automatic Ticket Municipality");
        ReflectionTestUtils.setField(municipality, "id", MUNICIPALITY_ID);
        VehicleType vehicleType = new VehicleType("Cargo Bike", 500, 100, 50, municipality);
        Hub hub = new Hub(municipality, "Central Hub", 38.7, -9.1);
        vehicle = new Vehicle("MT-EB-07", vehicleType, hub, pt.ua.MovingTree.enums.VehicleStatus.AVAILABLE, municipality);
        ReflectionTestUtils.setField(vehicle, "id", 31L);
        event = new TelemetryEventEntity(
                vehicle,
                municipality,
                TelemetryEventType.FAULT,
                Map.of("fault_type", "motor_overheat", "severity", "critical"),
                EVENT_TIME,
                EVENT_TIME.plusSeconds(1));
        ReflectionTestUtils.setField(event, "id", 51L);
        when(deadlineService.deadlineFor(MUNICIPALITY_ID, MaintenanceTicketSeverity.CRITICAL)).thenReturn(DEADLINE);
        when(ticketRepository.saveAndFlush(any(MaintenanceTicket.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(linkRepository.saveAndFlush(any(MaintenanceTicketTelemetryEvent.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    @DisplayName("Creates a telemetry ticket with the municipal deadline and links its fault event")
    void createsTicketWithDeadlineAndEventLink() {
        MaintenanceTicket ticket = service.createFromFault(vehicle, event).orElseThrow();

        assertEquals("motor_overheat", ticket.getType());
        assertEquals(MaintenanceTicketSeverity.CRITICAL, ticket.getSeverity());
        assertEquals(DEADLINE, ticket.getDeadline());
        assertEquals(MaintenanceTicketSource.TELEMETRY, ticket.getSource());
        assertEquals(MaintenanceTicketStatus.OPEN, ticket.getStatus());
        verify(deadlineService).deadlineFor(MUNICIPALITY_ID, MaintenanceTicketSeverity.CRITICAL);
        verify(historyService).record(
                eq(ticket),
                eq(MaintenanceTicketEventType.CREATED),
                eq(null),
                eq(null),
                eq(MaintenanceTicketStatus.OPEN),
                eq(null),
                eq(null));
        verify(linkRepository).saveAndFlush(any(MaintenanceTicketTelemetryEvent.class));
        verify(notifier).notifyOperators(ticket);
    }

    @Test
    @DisplayName("Ignores an unknown telemetry fault without creating a ticket")
    void ignoresUnknownFaultCode() {
        event = new TelemetryEventEntity(
                vehicle,
                vehicle.getMunicipality(),
                TelemetryEventType.FAULT,
                Map.of("fault_type", "unknown_fault", "severity", "critical"),
                EVENT_TIME,
                EVENT_TIME.plusSeconds(1));
        ReflectionTestUtils.setField(event, "id", 52L);

        assertTrue(service.createFromFault(vehicle, event).isEmpty());
        verifyNoInteractions(deadlineService, ticketRepository, linkRepository, historyService, notifier);
    }

    @Test
    @DisplayName("Does not create maintenance tickets for non-fault telemetry")
    void ignoresNonFaultEvents() {
        TelemetryEventEntity batteryEvent = new TelemetryEventEntity(
                vehicle,
                vehicle.getMunicipality(),
                TelemetryEventType.BATTERY,
                Map.of("battery_level", 50.0),
                EVENT_TIME,
                EVENT_TIME.plusSeconds(1));
        ReflectionTestUtils.setField(batteryEvent, "id", 53L);

        assertTrue(service.createFromFault(vehicle, batteryEvent).isEmpty());
        verifyNoInteractions(deadlineService, ticketRepository, linkRepository, historyService, notifier);
    }

    @Test
    @DisplayName("Promotes an existing ticket when a repeated fault has a higher severity")
    void promotesExistingTicketSeverity() {
        Instant existingDeadline = DEADLINE.minusSeconds(60);
        MaintenanceTicket existing = new MaintenanceTicket(
                vehicle,
                "motor_overheat",
                MaintenanceTicketSeverity.HIGH,
                existingDeadline,
                MaintenanceTicketSource.TELEMETRY);
        ReflectionTestUtils.setField(existing, "id", 72L);
        when(ticketRepository.findFirstByVehicle_IdAndTypeAndStatusNotOrderByIdAsc(
                        31L, "motor_overheat", MaintenanceTicketStatus.CLOSED))
                .thenReturn(java.util.Optional.of(existing));
        when(ticketRepository.saveAndFlush(existing)).thenReturn(existing);

        MaintenanceTicket ticket = service.createFromFault(vehicle, event).orElseThrow();

        assertEquals(MaintenanceTicketSeverity.CRITICAL, ticket.getSeverity());
        assertEquals(existingDeadline, ticket.getDeadline());
        verify(notifier, never()).notifyOperators(any());
        verify(historyService, never()).record(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("Creates a separate ticket when a different fault is reported")
    void createsSeparateTicketForDifferentFault() {
        event = new TelemetryEventEntity(
                vehicle,
                vehicle.getMunicipality(),
                TelemetryEventType.FAULT,
                Map.of("fault_type", "gps_failure", "severity", "low"),
                EVENT_TIME.plusSeconds(5),
                EVENT_TIME.plusSeconds(6));
        ReflectionTestUtils.setField(event, "id", 54L);
        when(deadlineService.deadlineFor(MUNICIPALITY_ID, MaintenanceTicketSeverity.LOW))
                .thenReturn(DEADLINE.plusSeconds(100));

        MaintenanceTicket ticket = service.createFromFault(vehicle, event).orElseThrow();

        assertEquals("gps_failure", ticket.getType());
        assertEquals(MaintenanceTicketSeverity.LOW, ticket.getSeverity());
        verify(notifier).notifyOperators(ticket);
    }
}
