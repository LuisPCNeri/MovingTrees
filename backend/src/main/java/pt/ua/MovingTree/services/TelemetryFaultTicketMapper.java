package pt.ua.MovingTree.services;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;
import pt.ua.MovingTree.enums.MaintenanceTicketSeverity;
import pt.ua.MovingTree.enums.MaintenanceTicketType;

@Component
public class TelemetryFaultTicketMapper {
    private static final Map<String, FaultMapping> MAPPINGS = Map.of(
            "motor_overheat", new FaultMapping(
                    MaintenanceTicketType.MOTOR_OVERHEAT,
                    Set.of(MaintenanceTicketSeverity.HIGH, MaintenanceTicketSeverity.CRITICAL)),
            "battery_failure", new FaultMapping(
                    MaintenanceTicketType.BATTERY_FAILURE,
                    Set.of(MaintenanceTicketSeverity.HIGH, MaintenanceTicketSeverity.CRITICAL)),
            "gps_failure", new FaultMapping(
                    MaintenanceTicketType.GPS_FAILURE,
                    Set.of(MaintenanceTicketSeverity.LOW, MaintenanceTicketSeverity.MEDIUM)),
            "brake_failure", new FaultMapping(
                    MaintenanceTicketType.BRAKE_FAILURE, Set.of(MaintenanceTicketSeverity.CRITICAL)),
            "lock_failure", new FaultMapping(
                    MaintenanceTicketType.LOCK_FAILURE,
                    Set.of(MaintenanceTicketSeverity.MEDIUM, MaintenanceTicketSeverity.HIGH)));

    public Optional<Mapping> map(Map<String, Object> payload) {
        Object rawFaultType = payload.get("fault_type");
        Object rawSeverity = payload.get("severity");
        if (!(rawFaultType instanceof String faultType) || !(rawSeverity instanceof String severity)) {
            return Optional.empty();
        }
        FaultMapping faultMapping = MAPPINGS.get(faultType);
        if (faultMapping == null) {
            return Optional.empty();
        }
        MaintenanceTicketSeverity parsedSeverity;
        try {
            parsedSeverity = MaintenanceTicketSeverity.valueOf(severity.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
        if (!faultMapping.allowedSeverities().contains(parsedSeverity)) {
            return Optional.empty();
        }
        return Optional.of(new Mapping(faultMapping.type(), parsedSeverity));
    }

    public record Mapping(MaintenanceTicketType type, MaintenanceTicketSeverity severity) {
    }

    private record FaultMapping(
            MaintenanceTicketType type, Set<MaintenanceTicketSeverity> allowedSeverities) {
    }
}
