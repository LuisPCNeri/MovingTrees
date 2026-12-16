package pt.ua.MovingTree.services.telemetry;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.domain.FaultHandler;
import pt.ua.MovingTree.domain.TelemetryEvent;
import pt.ua.MovingTree.domain.VehicleTelemetryUpdatedEvent;
import pt.ua.MovingTree.dtos.LiveVehicleResponse;
import pt.ua.MovingTree.entities.TelemetryEventEntity;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.repositories.TelemetryEventRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.services.AutomaticMaintenanceTicketService;
import pt.ua.MovingTree.services.AvailabilityRecomputationService;
import pt.ua.MovingTree.services.BatteryTelemetryStore;

@Service
public class TelemetryEventProcessor {
    private static final Logger LOGGER = LoggerFactory.getLogger(TelemetryEventProcessor.class);

    private final VehicleRepository vehicleRepository;
    private final TelemetryEventRepository telemetryEventRepository;
    private final BatteryTelemetryStore batteryTelemetryStore;
    private final ApplicationEventPublisher eventPublisher;
    private final AutomaticMaintenanceTicketService automaticMaintenanceTicketService;
    private final FaultHandler faultHandler;
    private final AvailabilityRecomputationService availabilityRecomputationService;
    private final MeterRegistry meterRegistry;

    public TelemetryEventProcessor(
            VehicleRepository vehicleRepository,
            TelemetryEventRepository telemetryEventRepository,
            BatteryTelemetryStore batteryTelemetryStore,
            ApplicationEventPublisher eventPublisher,
            AutomaticMaintenanceTicketService automaticMaintenanceTicketService,
            FaultHandler faultHandler,
            AvailabilityRecomputationService availabilityRecomputationService,
            MeterRegistry meterRegistry) {
        this.vehicleRepository = vehicleRepository;
        this.telemetryEventRepository = telemetryEventRepository;
        this.batteryTelemetryStore = batteryTelemetryStore;
        this.eventPublisher = eventPublisher;
        this.automaticMaintenanceTicketService = automaticMaintenanceTicketService;
        this.faultHandler = faultHandler;
        this.availabilityRecomputationService = availabilityRecomputationService;
        this.meterRegistry = meterRegistry;
    }

    @Transactional
    public boolean accept(TelemetryEvent event) {
        Optional<Vehicle> maybeVehicle =
                vehicleRepository.findForTelemetryProcessingByUniqueSerial(event.vehicleSerial());
        if (maybeVehicle.isEmpty()) {
            LOGGER.debug("Discarding telemetry for unknown vehicle {}", event.vehicleSerial());
            recordEvent(event, "unknown_vehicle");
            return false;
        }
        Vehicle vehicle = maybeVehicle.get();
        if (!vehicle.getMunicipality().getName().equals(event.municipality())) {
            LOGGER.debug(
                    "Discarding telemetry for vehicle {} from another municipality",
                    event.vehicleSerial());
            recordEvent(event, "municipality_mismatch");
            return false;
        }
        if (telemetryEventRepository.existsByVehicle_IdAndTypeAndEventTime(
                vehicle.getId(), event.type(), event.eventTime())) {
            LOGGER.debug("Ignoring duplicate telemetry event for vehicle {}", event.vehicleSerial());
            recordEvent(event, "duplicate");
            return false;
        }

        recordEvent(event, "accepted");
        recordDelay(event);

        TelemetryEventEntity persistedEvent = telemetryEventRepository.saveAndFlush(new TelemetryEventEntity(
                vehicle,
                vehicle.getMunicipality(),
                event.type(),
                event.payload(),
                event.eventTime(),
                event.receivedTime()));

        if (isLatest(vehicle, event)) {
            applyState(vehicle, event);
            vehicle.markTelemetrySeen(event.eventTime(), event.type());
            eventPublisher.publishEvent(new VehicleTelemetryUpdatedEvent(
                    vehicle.getMunicipality().getId(), LiveVehicleResponse.from(vehicle)));
        }
        if (event.type() == pt.ua.MovingTree.enums.TelemetryEventType.FAULT) {
            automaticMaintenanceTicketService.createFromFault(vehicle, persistedEvent);
        }
        availabilityRecomputationService.recompute(vehicle, "Telemetry " + event.type());
        return true;
    }

    private void recordEvent(TelemetryEvent event, String result) {
        Counter.builder("movingtrees.telemetry.events")
                .description("Telemetry events processed by the ingestion pipeline")
                .tags("event_type", event.type().name(), "result", result)
                .register(meterRegistry)
                .increment();
    }

    private void recordDelay(TelemetryEvent event) {
        Duration delay = Duration.between(event.eventTime(), event.receivedTime());
        if (delay.isNegative()) {
            delay = Duration.ZERO;
        }
        Timer.builder("movingtrees.telemetry.reception.delay")
                .description("Delay between telemetry event timestamp and backend reception")
                .tags("event_type", event.type().name(), "municipality", event.municipality())
                .publishPercentileHistogram()
                .register(meterRegistry)
                .record(delay.toNanos(), TimeUnit.NANOSECONDS);
    }

    private boolean isLatest(Vehicle vehicle, TelemetryEvent event) {
        return vehicle.getLastSeenAt() == null || !event.eventTime().isBefore(vehicle.getLastSeenAt());
    }

    private void applyState(Vehicle vehicle, TelemetryEvent event) {
        switch (event.type()) {
            case BATTERY -> {
                double level = ((Number) event.payload().get("battery_level")).doubleValue();
                vehicle.updateTelemetryBattery(level);
                batteryTelemetryStore.update(
                        event.municipality(), event.vehicleSerial(), level, event.eventTime());
            }
            case GPS -> vehicle.updateTelemetryLocation(
                    ((Number) event.payload().get("latitude")).doubleValue(),
                    ((Number) event.payload().get("longitude")).doubleValue(),
                    (String) event.payload().get("hub_id"),
                    (Boolean) event.payload().get("moving"));
            case LOCK -> vehicle.updateTelemetryLock((Boolean) event.payload().get("locked"));
            case FAULT -> faultHandler.handleFault(
                    vehicle,
                    (String) event.payload().get("fault_type"),
                    (String) event.payload().get("severity"));
            case HEARTBEAT -> {
            }
        }
    }
}
