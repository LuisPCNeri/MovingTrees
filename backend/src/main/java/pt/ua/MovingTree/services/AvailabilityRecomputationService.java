package pt.ua.MovingTree.services;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.domain.BatteryRuleEvaluator;
import pt.ua.MovingTree.domain.VehicleActivationBlocker;
import pt.ua.MovingTree.entities.AvailabilityEvent;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.enums.AvailabilityStatus;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;
import pt.ua.MovingTree.repositories.AvailabilityEventRepository;
import pt.ua.MovingTree.repositories.MaintenanceTicketRepository;

@Service
@Transactional
public class AvailabilityRecomputationService {
    private final BatteryRuleEvaluator batteryRuleEvaluator;
    private final MaintenanceTicketRepository maintenanceTicketRepository;
    private final AvailabilityEventRepository availabilityEventRepository;
    private final BatteryTelemetryStore batteryTelemetryStore;

    public AvailabilityRecomputationService(
            BatteryRuleEvaluator batteryRuleEvaluator,
            MaintenanceTicketRepository maintenanceTicketRepository,
            AvailabilityEventRepository availabilityEventRepository,
            BatteryTelemetryStore batteryTelemetryStore) {
        this.batteryRuleEvaluator = batteryRuleEvaluator;
        this.maintenanceTicketRepository = maintenanceTicketRepository;
        this.availabilityEventRepository = availabilityEventRepository;
        this.batteryTelemetryStore = batteryTelemetryStore;
    }

    public Optional<AvailabilityEvent> recompute(Vehicle vehicle, String trigger) {
        Objects.requireNonNull(vehicle, "vehicle is required");

        Set<VehicleActivationBlocker> blockers = findBlockers(vehicle);
        boolean targetAvailable = blockers.isEmpty();
        boolean currentlyAvailable = !vehicle.isPendingMaintenance();
        if (targetAvailable == currentlyAvailable) {
            return Optional.empty();
        }

        vehicle.markPendingMaintenance(!targetAvailable);
        AvailabilityStatus from = currentlyAvailable
                ? AvailabilityStatus.AVAILABLE
                : AvailabilityStatus.UNAVAILABLE;
        AvailabilityStatus to = targetAvailable
                ? AvailabilityStatus.AVAILABLE
                : AvailabilityStatus.UNAVAILABLE;
        return Optional.of(availabilityEventRepository.save(
                new AvailabilityEvent(vehicle, from, to, reasonFor(blockers, trigger))));
    }

    public Set<VehicleActivationBlocker> findBlockers(Vehicle vehicle) {
        Objects.requireNonNull(vehicle, "vehicle is required");

        Set<VehicleActivationBlocker> blockers = EnumSet.noneOf(VehicleActivationBlocker.class);
        Double batteryPercent = latestBatteryPercent(vehicle);
        Integer minimumPercent = vehicle.getMunicipality().getMinReservationBatteryPercent();
        if (batteryPercent == null
                || minimumPercent == null
                || batteryRuleEvaluator.isBelowMinimum(batteryPercent, minimumPercent)) {
            blockers.add(VehicleActivationBlocker.INSUFFICIENT_BATTERY);
        }
        if (vehicle.getLastFaultType() != null) {
            blockers.add(VehicleActivationBlocker.ACTIVE_FAULT);
        }
        if (vehicle.getId() != null
                && maintenanceTicketRepository.existsByVehicle_IdAndStatusNot(
                        vehicle.getId(), MaintenanceTicketStatus.CLOSED)) {
            blockers.add(VehicleActivationBlocker.OPEN_MAINTENANCE_TICKET);
        }
        return blockers;
    }

    public boolean isAvailable(Vehicle vehicle) {
        return findBlockers(vehicle).isEmpty();
    }

    private Double latestBatteryPercent(Vehicle vehicle) {
        if (vehicle.getMunicipality() == null) {
            return vehicle.getBatteryPercent();
        }
        return batteryTelemetryStore
                .latest(vehicle.getMunicipality().getName(), vehicle.getUniqueSerial())
                .map(BatteryTelemetryStore.BatteryReading::level)
                .orElse(vehicle.getBatteryPercent());
    }

    private String reasonFor(Set<VehicleActivationBlocker> blockers, String trigger) {
        if (blockers.isEmpty()) {
            return trigger == null || trigger.isBlank()
                    ? "Availability restrictions cleared"
                    : trigger;
        }
        String restrictions = blockers.stream()
                .map(VehicleActivationBlocker::description)
                .collect(Collectors.joining(", "));
        return "Vehicle unavailable: " + restrictions;
    }
}
