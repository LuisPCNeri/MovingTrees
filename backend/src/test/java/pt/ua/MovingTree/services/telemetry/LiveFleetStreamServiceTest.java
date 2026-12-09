package pt.ua.MovingTree.services.telemetry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.dtos.LiveVehicleResponse;
import pt.ua.MovingTree.enums.TelemetryEventType;
import pt.ua.MovingTree.enums.VehicleStatus;

class LiveFleetStreamServiceTest {
    private final LiveFleetStreamService service = new LiveFleetStreamService();

    @Test
    @DisplayName("Sends a live vehicle update to subscribers of the matching municipality")
    @Requirement("MT-44")
    void sendsUpdateToMatchingMunicipality() {
        RecordingSink lisbon = new RecordingSink();
        RecordingSink porto = new RecordingSink();
        service.subscribe(1L, null, lisbon);
        service.subscribe(2L, null, porto);
        LiveVehicleResponse vehicle = vehicle(42.0);

        service.publish(1L, vehicle);

        assertEquals(1, lisbon.updates.size());
        assertEquals(vehicle, lisbon.updates.get(0).vehicle());
        assertTrue(porto.updates.isEmpty());
    }

    @Test
    @DisplayName("Replays updates missed after the last received event id")
    @Requirement("MT-44")
    void replaysMissedUpdates() {
        service.publish(1L, vehicle(30.0));
        service.publish(1L, vehicle(42.0));
        RecordingSink sink = new RecordingSink();

        service.subscribe(1L, 1L, sink);

        assertEquals(1, sink.updates.size());
        assertEquals(42.0, sink.updates.get(0).vehicle().batteryPercent());
        assertEquals(2L, sink.updates.get(0).id());
    }

    @Test
    @DisplayName("Drops subscribers whose connection is no longer healthy")
    void dropsUnhealthySubscriber() {
        RecordingSink sink = new RecordingSink();
        sink.healthy = false;
        service.subscribe(1L, null, sink);

        service.heartbeat();
        service.publish(1L, vehicle(42.0));

        assertTrue(sink.updates.isEmpty());
    }

    private LiveVehicleResponse vehicle(double battery) {
        return new LiveVehicleResponse(
                1L, "MT-1", VehicleStatus.AVAILABLE, null, battery,
                null, null, null, null, null, null, null, TelemetryEventType.BATTERY,
                Instant.parse("2026-01-01T00:00:00Z"));
    }

    private static final class RecordingSink implements LiveUpdateSink {
        private final List<BufferedUpdate> updates = new CopyOnWriteArrayList<>();
        private boolean healthy = true;

        @Override
        public boolean send(long id, LiveVehicleResponse vehicle) {
            updates.add(new BufferedUpdate(id, vehicle));
            return healthy;
        }

        @Override
        public boolean heartbeat() {
            return healthy;
        }

        @Override
        public void complete() {
        }
    }

    private record BufferedUpdate(long id, LiveVehicleResponse vehicle) {
    }
}
