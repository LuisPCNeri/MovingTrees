package pt.ua.MovingTree.dtos;

import java.time.Instant;
import java.util.Map;
import pt.ua.MovingTree.enums.TelemetryEventType;

public record TelemetryHistoryItem(
        Long id,
        TelemetryEventType type,
        Instant eventTime,
        Instant receivedAt,
        Map<String, Object> payload,
        Instant bucketStart,
        Long eventCount,
        Double averageBatteryLevel,
        Double minimumBatteryLevel,
        Double maximumBatteryLevel) {
}
