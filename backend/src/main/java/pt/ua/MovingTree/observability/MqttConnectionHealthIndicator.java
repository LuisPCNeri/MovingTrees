package pt.ua.MovingTree.observability;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;
import pt.ua.MovingTree.services.telemetry.MqttTelemetryAdapter;

@Component
@ConditionalOnProperty(name = "telemetry.mqtt.enabled", havingValue = "true")
public class MqttConnectionHealthIndicator implements HealthIndicator {
    private final MqttTelemetryAdapter adapter;

    public MqttConnectionHealthIndicator(MqttTelemetryAdapter adapter) {
        this.adapter = adapter;
    }

    @Override
    public Health health() {
        return adapter.isConnected()
                ? Health.up().withDetail("broker", adapter.brokerUrl()).build()
                : Health.down().withDetail("broker", adapter.brokerUrl()).build();
    }
}
