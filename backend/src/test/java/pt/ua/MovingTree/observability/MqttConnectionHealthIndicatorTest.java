package pt.ua.MovingTree.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import pt.ua.MovingTree.services.telemetry.MqttTelemetryAdapter;
import pt.ua.MovingTree.services.telemetry.TelemetryMessageParser;
import tools.jackson.databind.ObjectMapper;

@DisplayName("MQTT connection health indicator tests")
class MqttConnectionHealthIndicatorTest {
    @Test
    @DisplayName("Reports down before the adapter connects to the broker")
    void reportsDownWhenNotConnected() {
        MqttTelemetryAdapter adapter = new MqttTelemetryAdapter(
                new TelemetryMessageParser(new ObjectMapper()),
                "127.0.0.1", 1883, "", "", new SimpleMeterRegistry());

        var health = new MqttConnectionHealthIndicator(adapter).health();

        assertEquals("DOWN", health.getStatus().getCode());
    }
}
