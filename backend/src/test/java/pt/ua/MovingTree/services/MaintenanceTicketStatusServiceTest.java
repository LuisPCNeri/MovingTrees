package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import pt.ua.MovingTree.dtos.AdvanceMaintenanceTicketStatusRequest;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.domain.FaultHandler;
import pt.ua.MovingTree.domain.VehicleActivationBlocker;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.MaintenanceTicketEventType;
import pt.ua.MovingTree.enums.MaintenanceTicketSeverity;
import pt.ua.MovingTree.enums.MaintenanceTicketSource;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.exceptions.MaintenanceTicketConflictException;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.repositories.MaintenanceTicketRepository;
import pt.ua.MovingTree.security.CallerContext;

@DisplayName("Maintenance ticket status service")
class MaintenanceTicketStatusServiceTest {
    private static final long MUNICIPALITY_ID = 17L;
    private static final long TICKET_ID = 42L;
    private static final Instant NOW = Instant.parse("2030-01-01T11:00:00Z");

    private final MaintenanceTicketRepository ticketRepository = mock(MaintenanceTicketRepository.class);
    private final AppUserRepository userRepository = mock(AppUserRepository.class);
    private final MaintenanceTicketHistoryService historyService = mock(MaintenanceTicketHistoryService.class);
    private final MaintenanceTicketOperatorAccessService operatorAccess =
            mock(MaintenanceTicketOperatorAccessService.class);
    private final VehicleLifecycleService vehicleLifecycleService = mock(VehicleLifecycleService.class);
    private final FaultHandler faultHandler = mock(FaultHandler.class);
    private final AvailabilityRecomputationService availabilityRecomputationService =
            mock(AvailabilityRecomputationService.class);
    private final CallerContext callerContext = mock(CallerContext.class);
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    private MaintenanceTicketStatusService service;
    private MaintenanceTicket ticket;
    private AppUser operator;
    private Vehicle vehicle;

    @BeforeEach
    void setUp() {
        service = new MaintenanceTicketStatusService(
                ticketRepository, userRepository, historyService, operatorAccess,
                vehicleLifecycleService, faultHandler, availabilityRecomputationService, callerContext, clock);
        operator = mock(AppUser.class);
        Municipality municipality = mock(Municipality.class);
        when(municipality.getMinReservationBatteryPercent()).thenReturn(25);
        vehicle = mock(Vehicle.class);
        when(vehicle.getId()).thenReturn(10L);
        when(vehicle.getUniqueSerial()).thenReturn("MT-001");
        when(vehicle.getMunicipality()).thenReturn(municipality);
        when(vehicle.getStatus()).thenReturn(VehicleStatus.MAINTENANCE);
        when(vehicle.isActive()).thenReturn(true);
        when(vehicle.getBatteryPercent()).thenReturn(80.0);
        ticket = new MaintenanceTicket(
                vehicle, "brake_failure", MaintenanceTicketSeverity.HIGH, NOW.plusSeconds(28_800),
                MaintenanceTicketSource.MANUAL);
        when(callerContext.role()).thenReturn(AppUserRole.FLEET_OPERATOR);
        when(operatorAccess.requireOperator())
                .thenReturn(new MaintenanceTicketOperatorAccessService.Operator(MUNICIPALITY_ID, operator));
        when(ticketRepository.findByIdAndMunicipality_Id(TICKET_ID, MUNICIPALITY_ID))
                .thenReturn(Optional.of(ticket));
        when(ticketRepository.save(any(MaintenanceTicket.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    @DisplayName("Advances a ticket and records the transition timestamp")
    void advancesTicketWithFixedTimestamp() {
        var response = service.advance(
                TICKET_ID, new AdvanceMaintenanceTicketStatusRequest(MaintenanceTicketStatus.IN_PROGRESS));

        assertEquals(MaintenanceTicketStatus.IN_PROGRESS, response.status());
        assertEquals(NOW, response.startedAt());
        verify(historyService).record(
                eq(ticket),
                eq(MaintenanceTicketEventType.STATUS_CHANGED),
                eq(operator),
                eq(MaintenanceTicketStatus.OPEN),
                eq(MaintenanceTicketStatus.IN_PROGRESS),
                eq(null),
                eq(null));
    }

    @Test
    @DisplayName("Closing the sole blocker restores vehicle availability")
    @Requirement("MT-48")
    void closingSoleBlockerRestoresAvailability() {
        resolveTicket();
        when(ticketRepository.existsByVehicle_IdAndStatusNot(10L, MaintenanceTicketStatus.CLOSED))
                .thenReturn(false);

        var response = service.advance(
                TICKET_ID, new AdvanceMaintenanceTicketStatusRequest(MaintenanceTicketStatus.CLOSED));

        assertEquals(MaintenanceTicketStatus.CLOSED, response.status());
        verify(faultHandler).clearFault(vehicle);
        verify(vehicleLifecycleService).restoreAvailability(vehicle, "Maintenance ticket closed");
    }

    @Test
    @DisplayName("Closing a ticket keeps the vehicle blocked by another open ticket")
    @Requirement("MT-48")
    void otherOpenTicketKeepsVehicleBlocked() {
        resolveTicket();
        when(ticketRepository.existsByVehicle_IdAndStatusNot(10L, MaintenanceTicketStatus.CLOSED))
                .thenReturn(true);
        when(availabilityRecomputationService.findBlockers(vehicle))
                .thenReturn(java.util.Set.of(VehicleActivationBlocker.OPEN_MAINTENANCE_TICKET));

        service.advance(TICKET_ID, new AdvanceMaintenanceTicketStatusRequest(MaintenanceTicketStatus.CLOSED));

        verify(faultHandler, never()).clearFault(any());
        verify(vehicleLifecycleService, never()).restoreAvailability(any(), any());
    }

    @Test
    @DisplayName("Closing a ticket keeps a low-battery vehicle blocked")
    @Requirement("MT-48")
    void lowBatteryKeepsVehicleBlocked() {
        resolveTicket();
        when(ticketRepository.existsByVehicle_IdAndStatusNot(10L, MaintenanceTicketStatus.CLOSED))
                .thenReturn(false);
        when(availabilityRecomputationService.findBlockers(vehicle))
                .thenReturn(java.util.Set.of(VehicleActivationBlocker.INSUFFICIENT_BATTERY));

        service.advance(TICKET_ID, new AdvanceMaintenanceTicketStatusRequest(MaintenanceTicketStatus.CLOSED));

        verify(vehicleLifecycleService, never()).restoreAvailability(any(), any());
    }

    @Test
    @DisplayName("Closing a ticket keeps a deactivated vehicle blocked")
    @Requirement("MT-48")
    void deactivatedVehicleKeepsVehicleBlocked() {
        resolveTicket();
        when(vehicle.isActive()).thenReturn(false);
        when(ticketRepository.existsByVehicle_IdAndStatusNot(10L, MaintenanceTicketStatus.CLOSED))
                .thenReturn(false);

        service.advance(TICKET_ID, new AdvanceMaintenanceTicketStatusRequest(MaintenanceTicketStatus.CLOSED));

        verify(vehicleLifecycleService, never()).restoreAvailability(any(), any());
    }

    @Test
    @DisplayName("Rejects an invalid status jump without recording history")
    void rejectsInvalidTransition() {
        assertThrows(MaintenanceTicketConflictException.class,
                () -> service.advance(TICKET_ID, new AdvanceMaintenanceTicketStatusRequest(MaintenanceTicketStatus.CLOSED)));

        verify(historyService, never()).record(any(), any(), any(), any(), any(), any(), any());
    }

    private void resolveTicket() {
        ticket.advanceTo(MaintenanceTicketStatus.IN_PROGRESS, NOW);
        ticket.advanceTo(MaintenanceTicketStatus.RESOLVED, NOW);
    }
}
