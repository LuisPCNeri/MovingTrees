package pt.ua.MovingTree.services.telemetry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import pt.ua.MovingTree.domain.TelemetryEvent;
import pt.ua.MovingTree.enums.TelemetryEventType;

abstract class TelemetrySourceContract {
    protected final List<TelemetryEvent> received = new CopyOnWriteArrayList<>();
    private TelemetrySource source;

    protected abstract TelemetrySource createSource();

    protected abstract void sendValidBatteryEvent();

    protected abstract void sendMalformedEvent();

    @BeforeEach
    void startSource() {
        source = createSource();
        source.start(received::add);
    }

    @AfterEach
    void stopSource() {
        source.close();
    }

    @Test
    @DisplayName("Delivers a valid telemetry event to the listener")
    void deliversValidEvent() {
        sendValidBatteryEvent();

        awaitEvents(1);
        assertEquals(TelemetryEventType.BATTERY, received.get(0).type());
        assertEquals(42.0, received.get(0).payload().get("battery_level"));
    }

    @Test
    @DisplayName("Drops a malformed telemetry message without crashing")
    void dropsMalformedMessage() throws InterruptedException {
        sendMalformedEvent();

        Thread.sleep(500);
        assertTrue(received.isEmpty());
    }

    private void awaitEvents(int count) {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(5));
        while (received.size() < count && Instant.now().isBefore(deadline)) {
            try {
                Thread.sleep(50);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return;
            }
        }
        assertEquals(count, received.size());
    }
}
