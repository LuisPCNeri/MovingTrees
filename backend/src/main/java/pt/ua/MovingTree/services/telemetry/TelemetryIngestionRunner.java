package pt.ua.MovingTree.services.telemetry;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "telemetry.mqtt.enabled", havingValue = "true")
public class TelemetryIngestionRunner {
    public TelemetryIngestionRunner(TelemetrySource source, TelemetryEventProcessor processor) {
        source.start(processor::accept);
    }
}
