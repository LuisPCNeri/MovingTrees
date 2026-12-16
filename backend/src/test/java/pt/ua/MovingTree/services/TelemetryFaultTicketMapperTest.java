package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import pt.ua.MovingTree.enums.MaintenanceTicketSeverity;
import pt.ua.MovingTree.enums.MaintenanceTicketType;

@DisplayName("Telemetry fault to ticket mapping")
class TelemetryFaultTicketMapperTest {
    private final TelemetryFaultTicketMapper mapper = new TelemetryFaultTicketMapper();

    @Test
    @DisplayName("Maps supported telemetry faults to matching ticket types and severities")
    void mapsSupportedFaultTypesAndSeverities() {
        assertEquals(
                new TelemetryFaultTicketMapper.Mapping(
                        MaintenanceTicketType.MOTOR_OVERHEAT, MaintenanceTicketSeverity.CRITICAL),
                mapper.map(Map.of("fault_type", "motor_overheat", "severity", "critical")).orElseThrow());
        assertEquals(
                new TelemetryFaultTicketMapper.Mapping(
                        MaintenanceTicketType.BATTERY_FAILURE, MaintenanceTicketSeverity.HIGH),
                mapper.map(Map.of("fault_type", "battery_failure", "severity", "high")).orElseThrow());
        assertEquals(
                new TelemetryFaultTicketMapper.Mapping(
                        MaintenanceTicketType.GPS_FAILURE, MaintenanceTicketSeverity.LOW),
                mapper.map(Map.of("fault_type", "gps_failure", "severity", "low")).orElseThrow());
        assertEquals(
                new TelemetryFaultTicketMapper.Mapping(
                        MaintenanceTicketType.BRAKE_FAILURE, MaintenanceTicketSeverity.CRITICAL),
                mapper.map(Map.of("fault_type", "brake_failure", "severity", "critical")).orElseThrow());
        assertEquals(
                new TelemetryFaultTicketMapper.Mapping(
                        MaintenanceTicketType.LOCK_FAILURE, MaintenanceTicketSeverity.MEDIUM),
                mapper.map(Map.of("fault_type", "lock_failure", "severity", "medium")).orElseThrow());
    }

    @Test
    @DisplayName("Does not map an unknown telemetry fault code")
    void rejectsUnknownFaultCode() {
        assertTrue(mapper.map(Map.of("fault_type", "unknown_fault", "severity", "critical")).isEmpty());
    }

    @Test
    @DisplayName("Does not map a severity that the telemetry schema disallows for a fault")
    void rejectsUnsupportedSeverityForFault() {
        assertTrue(mapper.map(Map.of("fault_type", "brake_failure", "severity", "high")).isEmpty());
    }
}
