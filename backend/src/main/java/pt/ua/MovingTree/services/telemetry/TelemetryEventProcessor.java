package pt.ua.MovingTree.services.telemetry;

import java.util.Optional;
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

    public TelemetryEventProcessor(
            VehicleRepository vehicleRepository,
            TelemetryEventRepository telemetryEventRepository,
            BatteryTelemetryStore batteryTelemetryStore,
            ApplicationEventPublisher eventPublisher,
            AutomaticMaintenanceTicketService automaticMaintenanceTicketService,
            FaultHandler faultHandler,
            AvailabilityRecomputationService availabilityRecomputationService) {
        this.vehicleRepository = vehicleRepository;
        this.telemetryEventRepository = telemetryEventRepository;
        this.batteryTelemetryStore = batteryTelemetryStore;
        this.eventPublisher = eventPublisher;
        this.automaticMaintenanceTicketService = automaticMaintenanceTicketService;
        this.faultHandler = faultHandler;
        this.availabilityRecomputationService = availabilityRecomputationService;
    }

    @Transactional
    public boolean accept(TelemetryEvent event) {
        Optional<Vehicle> maybeVehicle =
                vehicleRepository.findForTelemetryProcessingByUniqueSerial(event.vehicleSerial());
        if (maybeVehicle.isEmpty()) {
            LOGGER.debug("Discarding telemetry for unknown vehicle {}", event.vehicleSerial());
            return false;
        }
        Vehicle vehicle = maybeVehicle.get();
        if (!vehicle.getMunicipality().getName().equals(event.municipality())) {
            LOGGER.debug(
                    "Discarding telemetry for vehicle {} from another municipality",
                    event.vehicleSerial());
            return false;
        }
        if (telemetryEventRepository.existsByVehicle_IdAndTypeAndEventTime(
                vehicle.getId(), event.type(), event.eventTime())) {
            LOGGER.debug("Ignoring duplicate telemetry event for vehicle {}", event.vehicleSerial());
            return false;
        }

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
