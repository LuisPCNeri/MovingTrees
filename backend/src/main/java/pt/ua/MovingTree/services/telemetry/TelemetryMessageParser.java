package pt.ua.MovingTree.services.telemetry;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;
import pt.ua.MovingTree.domain.TelemetryEvent;
import pt.ua.MovingTree.enums.TelemetryEventType;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class TelemetryMessageParser {
    private static final int SCHEMA_VERSION = 1;
    private static final Set<String> HEARTBEAT_KEYS = Set.of();
    private static final Set<String> BATTERY_KEYS = Set.of("battery_level");
    private static final Set<String> GPS_KEYS = Set.of("latitude", "longitude", "hub_id", "moving");
    private static final Set<String> LOCK_KEYS = Set.of("locked");
    private static final Set<String> FAULT_KEYS = Set.of("fault_type", "severity");
    private static final Set<String> FAULT_TYPES = Set.of(
            "motor_overheat", "battery_failure", "gps_failure", "brake_failure", "lock_failure");
    private static final Set<String> SEVERITIES = Set.of("low", "medium", "high", "critical");
    private static final Map<String, Set<String>> SEVERITIES_BY_FAULT = Map.of(
            "motor_overheat", Set.of("high", "critical"),
            "battery_failure", Set.of("high", "critical"),
            "gps_failure", Set.of("low", "medium"),
            "brake_failure", Set.of("critical"),
            "lock_failure", Set.of("medium", "high"));

    private final ObjectMapper objectMapper;

    public TelemetryMessageParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public Optional<TelemetryEvent> parse(String topic, byte[] payload, Instant receivedTime) {
        try {
            String[] topicSegments = topic.split("/", -1);
            if (topicSegments.length != 3
                    || !"telemetry".equals(topicSegments[0])
                    || topicSegments[1].isBlank()
                    || topicSegments[2].isBlank()) {
                return Optional.empty();
            }

            JsonNode event = objectMapper.readTree(payload);
            if (!event.isObject()
                    || event.path("schema_version").asInt(-1) != SCHEMA_VERSION
                    || !topicSegments[1].equals(event.path("municipality").asText())
                    || !topicSegments[2].equals(event.path("vehicle_id").asText())) {
                return Optional.empty();
            }

            TelemetryEventType type = TelemetryEventType.valueOf(
                    event.path("event_type").asText().toUpperCase(java.util.Locale.ROOT));
            Instant eventTime = Instant.parse(event.path("timestamp").asText());
            if (eventTime.isAfter(receivedTime)) {
                return Optional.empty();
            }
            Map<String, Object> data = parseData(type, event.path("data"));
            if (data == null) {
                return Optional.empty();
            }
            return Optional.of(new TelemetryEvent(
                    topicSegments[1],
                    topicSegments[2],
                    type,
                    data,
                    eventTime,
                    receivedTime));
        } catch (JacksonException | DateTimeParseException | IllegalArgumentException exception) {
            return Optional.empty();
        }
    }

    private Map<String, Object> parseData(TelemetryEventType type, JsonNode data) {
        if (!data.isObject()) {
            return null;
        }
        return switch (type) {
            case HEARTBEAT -> keysMatch(data, HEARTBEAT_KEYS) ? Map.of() : null;
            case BATTERY -> parseBattery(data);
            case GPS -> parseGps(data);
            case LOCK -> parseLock(data);
            case FAULT -> parseFault(data);
        };
    }

    private Map<String, Object> parseBattery(JsonNode data) {
        if (!keysMatch(data, BATTERY_KEYS) || !data.path("battery_level").isNumber()) {
            return null;
        }
        double level = data.path("battery_level").asDouble();
        if (level < 0 || level > 100) {
            return null;
        }
        return Map.of("battery_level", level);
    }

    private Map<String, Object> parseGps(JsonNode data) {
        if (!keysMatch(data, GPS_KEYS)
                || !data.path("latitude").isNumber()
                || !data.path("longitude").isNumber()
                || !data.path("moving").isBoolean()) {
            return null;
        }
        double latitude = data.path("latitude").asDouble();
        double longitude = data.path("longitude").asDouble();
        if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
            return null;
        }
        JsonNode hubId = data.path("hub_id");
        if (!hubId.isNull() && !hubId.isTextual()) {
            return null;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("latitude", latitude);
        payload.put("longitude", longitude);
        payload.put("hub_id", hubId.isNull() ? null : hubId.asText());
        payload.put("moving", data.path("moving").asBoolean());
        return payload;
    }

    private Map<String, Object> parseLock(JsonNode data) {
        if (!keysMatch(data, LOCK_KEYS) || !data.path("locked").isBoolean()) {
            return null;
        }
        return Map.of("locked", data.path("locked").asBoolean());
    }

    private Map<String, Object> parseFault(JsonNode data) {
        if (!keysMatch(data, FAULT_KEYS)
                || !data.path("fault_type").isTextual()
                || !data.path("severity").isTextual()) {
            return null;
        }
        String faultType = data.path("fault_type").asText();
        String severity = data.path("severity").asText();
        if (!FAULT_TYPES.contains(faultType)
                || !SEVERITIES.contains(severity)
                || !SEVERITIES_BY_FAULT.get(faultType).contains(severity)) {
            return null;
        }
        return Map.of("fault_type", faultType, "severity", severity);
    }

    private boolean keysMatch(JsonNode data, Set<String> expected) {
        if (data.size() != expected.size()) {
            return false;
        }
        for (String key : expected) {
            if (!data.has(key)) {
                return false;
            }
        }
        return true;
    }
}
