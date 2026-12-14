package pt.ua.MovingTree.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pt.ua.MovingTree.domain.FaultHandler.FaultHandlingResult;
import pt.ua.MovingTree.entities.Hub;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.entities.VehicleType;
import pt.ua.MovingTree.enums.AvailabilityStatus;
import pt.ua.MovingTree.enums.VehicleStatus;

@ExtendWith(MockitoExtension.class)
@DisplayName("Fault handler")
class FaultHandlerTest {
    @Mock
    private NotificationService notificationService;
    @InjectMocks
    private FaultHandler handler;

    private Vehicle vehicle;

    @BeforeEach
    void setUp() {
        Municipality municipality = new Municipality("Lisbon");
        VehicleType type = new VehicleType("Cargo bike", 500, 100, 60, municipality);
        Hub hub = new Hub(municipality, "Central Hub", 38.7, -9.1);
        vehicle = new Vehicle("MT-1", type, hub, VehicleStatus.AVAILABLE, municipality);
    }

    @Test
    @DisplayName("Marks the vehicle unavailable and notifies the operator for a new fault")
    @Requirement("MT-45")
    void marksUnavailableAndNotifiesForNewFault() {
        FaultHandlingResult result = handler.handleFault(vehicle, "brake_failure", "critical");

        assertEquals("brake_failure", vehicle.getLastFaultType());
        assertEquals("critical", vehicle.getLastFaultSeverity());
        assertFalse(vehicle.isPendingMaintenance());
        assertFalse(result.repeatedFault());
        assertTrue(result.notificationSent());
        assertTrue(result.changesAvailability());
        assertEquals(AvailabilityStatus.UNAVAILABLE, result.targetAvailability());
        verify(notificationService).notifyOperators(
                vehicle, FaultHandler.FAULT_NOTIFICATION_TYPE, "MT-1");
    }

    @Test
    @DisplayName("Does not notify again for a repeated identical fault event")
    @Requirement("MT-45")
    void doesNotNotifyAgainForRepeatedIdenticalFault() {
        handler.handleFault(vehicle, "motor_overheat", "high");
        FaultHandlingResult repeated = handler.handleFault(vehicle, "motor_overheat", "high");

        assertTrue(repeated.repeatedFault());
        assertFalse(repeated.notificationSent());
        assertFalse(repeated.changesAvailability());
        assertNull(repeated.targetAvailability());
        assertFalse(vehicle.isPendingMaintenance());
        verify(notificationService, times(1)).notifyOperators(
                any(Vehicle.class), eq(FaultHandler.FAULT_NOTIFICATION_TYPE), eq("MT-1"));
    }

    @Test
    @DisplayName("Notifies the operator again when a different fault is reported")
    @Requirement("MT-45")
    void notifiesAgainForDifferentFault() {
        handler.handleFault(vehicle, "motor_overheat", "high");
        FaultHandlingResult second = handler.handleFault(vehicle, "brake_failure", "critical");

        assertFalse(second.repeatedFault());
        assertTrue(second.notificationSent());
        assertEquals("brake_failure", vehicle.getLastFaultType());
        assertEquals("critical", vehicle.getLastFaultSeverity());
        verify(notificationService, times(2)).notifyOperators(
                any(Vehicle.class), eq(FaultHandler.FAULT_NOTIFICATION_TYPE), eq("MT-1"));
    }

    @Test
    @DisplayName("Notifies the operator again when the same fault escalates in severity")
    @Requirement("MT-45")
    void notifiesAgainWhenSeverityEscalates() {
        handler.handleFault(vehicle, "motor_overheat", "high");
        FaultHandlingResult escalated = handler.handleFault(vehicle, "motor_overheat", "critical");

        assertFalse(escalated.repeatedFault());
        assertTrue(escalated.notificationSent());
        assertEquals("critical", vehicle.getLastFaultSeverity());
        verify(notificationService, times(2)).notifyOperators(
                any(Vehicle.class), eq(FaultHandler.FAULT_NOTIFICATION_TYPE), eq("MT-1"));
    }

    @Test
    @DisplayName("Notifies again when an identical fault returns after being cleared")
    @Requirement("MT-45")
    void notifiesAgainWhenIdenticalFaultReturnsAfterClear() {
        handler.handleFault(vehicle, "lock_failure", "medium");
        handler.clearFault(vehicle);
        FaultHandlingResult returned = handler.handleFault(vehicle, "lock_failure", "medium");

        assertFalse(returned.repeatedFault());
        assertTrue(returned.notificationSent());
        verify(notificationService, times(2)).notifyOperators(
                any(Vehicle.class), eq(FaultHandler.FAULT_NOTIFICATION_TYPE), eq("MT-1"));
    }

    @Test
    @DisplayName("Keeps the vehicle unavailable while the fault remains active")
    @Requirement("MT-45")
    void keepsUnavailableWhileFaultRemainsActive() {
        vehicle.markPendingMaintenance(true);
        handler.handleFault(vehicle, "gps_failure", "medium");

        assertFalse(handler.canRestoreAvailability(vehicle, false));
        assertFalse(handler.restoreAvailabilityIfClear(vehicle, false));
        assertTrue(vehicle.isPendingMaintenance());
    }

    @Test
    @DisplayName("Keeps the vehicle unavailable while maintenance remains open")
    @Requirement("MT-45")
    void keepsUnavailableWhileMaintenanceRemainsOpen() {
        vehicle.markPendingMaintenance(true);

        assertFalse(handler.canRestoreAvailability(vehicle, true));
        assertFalse(handler.restoreAvailabilityIfClear(vehicle, true));
        assertTrue(vehicle.isPendingMaintenance());
    }

    @Test
    @DisplayName("Restores availability only when no fault or maintenance remains")
    @Requirement("MT-45")
    void restoresAvailabilityOnlyWhenClear() {
        handler.handleFault(vehicle, "brake_failure", "critical");
        handler.clearFault(vehicle);

        assertTrue(handler.canRestoreAvailability(vehicle, false));
        assertTrue(handler.restoreAvailabilityIfClear(vehicle, false));
        assertFalse(vehicle.isPendingMaintenance());
        assertNull(vehicle.getLastFaultType());
        assertNull(vehicle.getLastFaultSeverity());
    }

    @Test
    @DisplayName("Does not restore after the fault clears if maintenance is still open")
    @Requirement("MT-45")
    void doesNotRestoreAfterFaultClearsWhileMaintenanceOpen() {
        handler.handleFault(vehicle, "brake_failure", "critical");
        vehicle.markPendingMaintenance(true);
        handler.clearFault(vehicle);

        assertFalse(handler.canRestoreAvailability(vehicle, true));
        assertFalse(handler.restoreAvailabilityIfClear(vehicle, true));
        assertTrue(vehicle.isPendingMaintenance());
    }

    @Test
    @DisplayName("Rejects a blank fault type or severity without notifying")
    void rejectsInvalidFaultData() {
        assertThrows(IllegalArgumentException.class, () -> handler.handleFault(vehicle, null, "high"));
        assertThrows(IllegalArgumentException.class, () -> handler.handleFault(vehicle, " ", "high"));
        assertThrows(IllegalArgumentException.class, () -> handler.handleFault(vehicle, "motor_overheat", null));
        assertThrows(IllegalArgumentException.class, () -> handler.handleFault(vehicle, "motor_overheat", " "));

        verifyNoInteractions(notificationService);
        assertNull(vehicle.getLastFaultType());
        assertFalse(vehicle.isPendingMaintenance());
    }

    @Test
    @DisplayName("Requires a vehicle for handling and recovery decisions")
    void rejectsMissingVehicle() {
        assertThrows(NullPointerException.class, () -> handler.handleFault(null, "brake_failure", "critical"));
        assertThrows(NullPointerException.class, () -> handler.canRestoreAvailability(null, false));
        assertThrows(NullPointerException.class, () -> handler.restoreAvailabilityIfClear(null, false));
        assertThrows(NullPointerException.class, () -> handler.clearFault(null));

        verify(notificationService, never()).notifyOperators(any(), any(), any());
    }
}
