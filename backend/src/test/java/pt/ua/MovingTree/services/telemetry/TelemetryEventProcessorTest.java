package pt.ua.MovingTree.services.telemetry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import pt.ua.MovingTree.domain.FaultHandler;
import pt.ua.MovingTree.domain.TelemetryEvent;
import pt.ua.MovingTree.domain.VehicleTelemetryUpdatedEvent;
import pt.ua.MovingTree.entities.Hub;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.entities.VehicleType;
import pt.ua.MovingTree.enums.TelemetryEventType;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.repositories.TelemetryEventRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.services.AutomaticMaintenanceTicketService;
import pt.ua.MovingTree.services.AvailabilityRecomputationService;
import pt.ua.MovingTree.services.BatteryTelemetryStore;

@ExtendWith(MockitoExtension.class)
class TelemetryEventProcessorTest {
    private static final Instant EVENT_TIME = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant RECEIVED_AT = Instant.parse("2026-01-01T00:00:01Z");

    @Mock
    private VehicleRepository vehicleRepository;
    @Mock
    private TelemetryEventRepository telemetryEventRepository;
    @Mock
    private BatteryTelemetryStore batteryTelemetryStore;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private AutomaticMaintenanceTicketService automaticMaintenanceTicketService;
    @Mock
    private FaultHandler faultHandler;
    @Mock
    private AvailabilityRecomputationService availabilityRecomputationService;

    private TelemetryEventProcessor processor;

    private Vehicle vehicle;

    @BeforeEach
    void setUp() {
        processor = new TelemetryEventProcessor(
                vehicleRepository,
                telemetryEventRepository,
                batteryTelemetryStore,
                eventPublisher,
                automaticMaintenanceTicketService,
                faultHandler,
                availabilityRecomputationService,
                new SimpleMeterRegistry());
        Municipality municipality = new Municipality("Lisbon");
        VehicleType type = new VehicleType("E-Scooter", 500, 100, 60, municipality);
        Hub hub = new Hub(municipality, "Central Hub", 38.7, -9.1);
        vehicle = new Vehicle("MT-1", type, hub, VehicleStatus.AVAILABLE, municipality);
        when(vehicleRepository.findForTelemetryProcessingByUniqueSerial("MT-1")).thenReturn(Optional.of(vehicle));
    }

    @Test
    @DisplayName("Updates the vehicle battery to 42% from a telemetry event")
    void updatesVehicleBattery() {
        boolean accepted = processor.accept(batteryEvent("Lisbon", 42.0, EVENT_TIME));

        assertTrue(accepted);
        assertEquals(42.0, vehicle.getBatteryPercent());
        assertEquals(EVENT_TIME, vehicle.getLastSeenAt());
        assertEquals(TelemetryEventType.BATTERY, vehicle.getLastEventType());
        verify(telemetryEventRepository).saveAndFlush(any());
        verify(batteryTelemetryStore).update("Lisbon", "MT-1", 42.0, EVENT_TIME);
        verify(eventPublisher).publishEvent(any(VehicleTelemetryUpdatedEvent.class));
        verifyNoInteractions(automaticMaintenanceTicketService);
    }

    @Test
    @DisplayName("Rejects telemetry for a vehicle from another municipality")
    void rejectsVehicleFromAnotherMunicipality() {
        boolean accepted = processor.accept(batteryEvent("Porto", 42.0, EVENT_TIME));

        assertFalse(accepted);
        assertNull(vehicle.getBatteryPercent());
        verifyNoInteractions(
                telemetryEventRepository, batteryTelemetryStore, eventPublisher, automaticMaintenanceTicketService);
    }

    @Test
    @DisplayName("Creates an automatic maintenance ticket for a fault telemetry event")
    void createsAutomaticTicketForFaultEvent() {
        TelemetryEvent fault = new TelemetryEvent(
                "Lisbon",
                "MT-1",
                TelemetryEventType.FAULT,
                Map.of("fault_type", "motor_overheat", "severity", "critical"),
                EVENT_TIME,
                RECEIVED_AT);
        when(telemetryEventRepository.saveAndFlush(any())).thenAnswer(invocation -> {
            pt.ua.MovingTree.entities.TelemetryEventEntity persisted = invocation.getArgument(0);
            org.springframework.test.util.ReflectionTestUtils.setField(persisted, "id", 100L);
            return persisted;
        });

        assertTrue(processor.accept(fault));

        verify(automaticMaintenanceTicketService).createFromFault(
                eq(vehicle), org.mockito.ArgumentMatchers.argThat(event ->
                        event.getId().equals(100L) && event.getType() == TelemetryEventType.FAULT));
    }

    @Test
    @DisplayName("Ignores a duplicated telemetry event")
    void ignoresDuplicateEvent() {
        when(telemetryEventRepository.existsByVehicle_IdAndTypeAndEventTime(
                null, TelemetryEventType.BATTERY, EVENT_TIME)).thenReturn(true);

        boolean accepted = processor.accept(batteryEvent("Lisbon", 42.0, EVENT_TIME));

        assertFalse(accepted);
        assertNull(vehicle.getBatteryPercent());
        verify(telemetryEventRepository, never()).saveAndFlush(any());
        verifyNoInteractions(batteryTelemetryStore, eventPublisher, automaticMaintenanceTicketService);
    }

    @Test
    @DisplayName("Keeps the newest state when an older telemetry event arrives late")
    void keepsNewestStateForLateEvent() {
        vehicle.markTelemetrySeen(EVENT_TIME.plusSeconds(60), TelemetryEventType.LOCK);

        boolean accepted = processor.accept(batteryEvent("Lisbon", 42.0, EVENT_TIME));

        assertTrue(accepted);
        assertNull(vehicle.getBatteryPercent());
        assertEquals(TelemetryEventType.LOCK, vehicle.getLastEventType());
        verify(telemetryEventRepository).saveAndFlush(any());
        verifyNoInteractions(batteryTelemetryStore, eventPublisher, automaticMaintenanceTicketService);
    }

    private TelemetryEvent batteryEvent(String municipality, double level, Instant eventTime) {
        return new TelemetryEvent(
                municipality,
                "MT-1",
                TelemetryEventType.BATTERY,
                Map.of("battery_level", level),
                eventTime,
                RECEIVED_AT);
    }
}
