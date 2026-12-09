package pt.ua.MovingTree.services.telemetry;

import pt.ua.MovingTree.domain.TelemetryEvent;

public interface TelemetrySource extends AutoCloseable {
    void start(TelemetryEventSink sink);

    @Override
    void close();

    @FunctionalInterface
    interface TelemetryEventSink {
        void onEvent(TelemetryEvent event);
    }
}
