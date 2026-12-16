package pt.ua.MovingTree.domain;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import pt.ua.MovingTree.enums.TelemetryEventType;

public record TelemetryEvent(
        String municipality,
        String vehicleSerial,
        TelemetryEventType type,
        Map<String, Object> payload,
        Instant eventTime,
        Instant receivedTime) {

    public TelemetryEvent {
        payload = Collections.unmodifiableMap(new LinkedHashMap<>(payload));
    }
}
