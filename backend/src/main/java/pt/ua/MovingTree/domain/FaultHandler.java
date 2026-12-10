package pt.ua.MovingTree.domain;

import java.util.Objects;
import org.springframework.stereotype.Component;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.enums.AvailabilityStatus;

@Component
public class FaultHandler {
    public static final String FAULT_NOTIFICATION_TYPE = "VEHICLE_FAULT";

    private final NotificationService notificationService;

    public FaultHandler(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    public FaultHandlingResult handleFault(Vehicle vehicle, String faultType, String severity) {
        Objects.requireNonNull(vehicle, "vehicle is required");
        requireText(faultType, "faultType");
        requireText(severity, "severity");

        boolean hadActiveFault = vehicle.getLastFaultType() != null;
        boolean repeatedFault = Objects.equals(vehicle.getLastFaultType(), faultType)
                && Objects.equals(vehicle.getLastFaultSeverity(), severity);

        vehicle.updateTelemetryFault(faultType, severity);
        vehicle.markPendingMaintenance(true);

        boolean notificationSent = false;
        if (!repeatedFault) {
            notificationService.notifyOperators(
                    vehicle, FAULT_NOTIFICATION_TYPE, vehicle.getUniqueSerial());
            notificationSent = true;
        }

        AvailabilityStatus targetAvailability =
                hadActiveFault ? null : AvailabilityStatus.UNAVAILABLE;
        return new FaultHandlingResult(
                faultType, severity, repeatedFault, notificationSent, targetAvailability);
    }

    public boolean canRestoreAvailability(Vehicle vehicle, boolean hasOpenMaintenance) {
        Objects.requireNonNull(vehicle, "vehicle is required");
        return vehicle.getLastFaultType() == null && !hasOpenMaintenance;
    }

    public boolean restoreAvailabilityIfClear(Vehicle vehicle, boolean hasOpenMaintenance) {
        if (!canRestoreAvailability(vehicle, hasOpenMaintenance)) {
            return false;
        }
        vehicle.markPendingMaintenance(false);
        return true;
    }

    public void clearFault(Vehicle vehicle) {
        Objects.requireNonNull(vehicle, "vehicle is required");
        vehicle.clearTelemetryFault();
    }

    private void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
    }

    public record FaultHandlingResult(
            String faultType,
            String severity,
            boolean repeatedFault,
            boolean notificationSent,
            AvailabilityStatus targetAvailability) {

        public boolean changesAvailability() {
            return targetAvailability != null;
        }
    }
}
