package pt.ua.MovingTree.services.telemetry;

import java.time.Instant;

public class InMemoryTelemetrySource implements TelemetrySource {
    private final TelemetryMessageParser parser;
    private TelemetryEventSink sink;

    public InMemoryTelemetrySource(TelemetryMessageParser parser) {
        this.parser = parser;
    }

    @Override
    public void start(TelemetryEventSink sink) {
        this.sink = sink;
    }

    public void send(String topic, String payload) {
        parser.parse(topic, payload.getBytes(), Instant.now()).ifPresent(event -> {
            TelemetryEventSink currentSink = sink;
            if (currentSink != null) {
                currentSink.onEvent(event);
            }
        });
    }

    @Override
    public void close() {
        sink = null;
    }
}
