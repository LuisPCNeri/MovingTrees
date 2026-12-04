package pt.ua.MovingTree.services;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class SimulatorTelemetryHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(SimulatorTelemetryHandler.class);

    private final ObjectMapper objectMapper;
    private final BatteryTelemetryStore batteryTelemetryStore;

    public SimulatorTelemetryHandler(ObjectMapper objectMapper, BatteryTelemetryStore batteryTelemetryStore) {
        this.objectMapper = objectMapper;
        this.batteryTelemetryStore = batteryTelemetryStore;
    }

    public boolean acceptBatteryEvent(String topic, byte[] payload) {
        try {
            String[] topicSegments = topic.split("/", -1);
            if (topicSegments.length != 3 || !"telemetry".equals(topicSegments[0])) {
                return false;
            }

            JsonNode event = objectMapper.readTree(payload);
            if (event.path("schema_version").asInt(-1) != 1
                    || !"battery".equals(event.path("event_type").asText())
                    || !topicSegments[1].equals(event.path("municipality").asText())
                    || !topicSegments[2].equals(event.path("vehicle_id").asText())) {
                return false;
            }

            JsonNode levelNode = event.path("data").path("battery_level");
            if (!levelNode.isNumber()) {
                return false;
            }
            double level = levelNode.doubleValue();
            if (!Double.isFinite(level) || level < 0 || level > 100) {
                return false;
            }
            Instant reportedAt = Instant.parse(event.path("timestamp").asText());
            batteryTelemetryStore.update(topicSegments[1], topicSegments[2], level, reportedAt);
            return true;
        } catch (JacksonException | DateTimeParseException exception) {
            LOGGER.warn("Ignoring malformed simulator battery event on {}", topic, exception);
            return false;
        }
    }
}
