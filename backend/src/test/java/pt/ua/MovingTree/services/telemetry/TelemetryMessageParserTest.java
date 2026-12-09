package pt.ua.MovingTree.services.telemetry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import pt.ua.MovingTree.domain.TelemetryEvent;
import pt.ua.MovingTree.enums.TelemetryEventType;
import tools.jackson.databind.ObjectMapper;

class TelemetryMessageParserTest {
    private static final Instant RECEIVED_AT = Instant.parse("2026-01-01T00:00:01Z");
    private final TelemetryMessageParser parser = new TelemetryMessageParser(new ObjectMapper());

    @Test
    @DisplayName("Parses a valid battery event from the telemetry topic")
    void parsesValidBatteryEvent() {
        Optional<TelemetryEvent> event = parser.parse(
                "telemetry/Lisbon/MT-1",
                payload("battery", "{\"battery_level\": 42}"),
                RECEIVED_AT);

        assertTrue(event.isPresent());
        assertEquals("Lisbon", event.get().municipality());
        assertEquals("MT-1", event.get().vehicleSerial());
        assertEquals(TelemetryEventType.BATTERY, event.get().type());
        assertEquals(42.0, event.get().payload().get("battery_level"));
        assertEquals(Instant.parse("2026-01-01T00:00:00Z"), event.get().eventTime());
        assertEquals(RECEIVED_AT, event.get().receivedTime());
    }

    @Test
    @DisplayName("Parses valid GPS, lock, fault and heartbeat events")
    void parsesOtherValidEventTypes() {
        assertTrue(parser.parse("telemetry/Lisbon/MT-1",
                payload("gps", "{\"latitude\": 38.7, \"longitude\": -9.1, \"hub_id\": null, \"moving\": true}"),
                RECEIVED_AT).isPresent());
        assertTrue(parser.parse("telemetry/Lisbon/MT-1",
                payload("lock", "{\"locked\": true}"), RECEIVED_AT).isPresent());
        assertTrue(parser.parse("telemetry/Lisbon/MT-1",
                payload("fault", "{\"fault_type\": \"brake_failure\", \"severity\": \"critical\"}"),
                RECEIVED_AT).isPresent());
        assertTrue(parser.parse("telemetry/Lisbon/MT-1",
                payload("heartbeat", "{}"), RECEIVED_AT).isPresent());
    }

    @Test
    @DisplayName("Discards malformed payloads and mismatched topics")
    void discardsMalformedMessages() {
        assertTrue(parser.parse("telemetry/Lisbon/MT-1", "{not-json".getBytes(), RECEIVED_AT).isEmpty());
        assertTrue(parser.parse("telemetry/Lisbon/MT-1",
                payload("battery", "{\"battery_level\": 150}"), RECEIVED_AT).isEmpty());
        assertTrue(parser.parse("telemetry/Lisbon/MT-1",
                payload("battery", "{\"battery_level\": \"full\"}"), RECEIVED_AT).isEmpty());
        assertTrue(parser.parse("telemetry/Lisbon/MT-1",
                payload("battery", "{\"battery_level\": 42, \"extra\": true}"), RECEIVED_AT).isEmpty());
        assertTrue(parser.parse("telemetry/Lisbon/MT-1",
                payload("fault", "{\"fault_type\": \"gps_failure\", \"severity\": \"critical\"}"),
                RECEIVED_AT).isEmpty());
        assertTrue(parser.parse("telemetry/Lisbon/MT-1",
                payload("unknown", "{}"), RECEIVED_AT).isEmpty());
        assertTrue(parser.parse("telemetry/Porto/MT-1",
                payload("battery", "{\"battery_level\": 42}"), RECEIVED_AT).isEmpty());
        assertTrue(parser.parse("other/Lisbon/MT-1",
                payload("battery", "{\"battery_level\": 42}"), RECEIVED_AT).isEmpty());
        assertTrue(parser.parse("telemetry/Lisbon/MT-1",
                ("{\"schema_version\": 2, \"event_type\": \"battery\", \"timestamp\": \"2026-01-01T00:00:00Z\", "
                        + "\"vehicle_id\": \"MT-1\", \"municipality\": \"Lisbon\", "
                        + "\"data\": {\"battery_level\": 42}}").getBytes(), RECEIVED_AT).isEmpty());
        assertTrue(parser.parse("telemetry/Lisbon/MT-1",
                payload("battery", "{\"battery_level\": 42}"),
                RECEIVED_AT.minusSeconds(2)).isEmpty());
    }

    private byte[] payload(String type, String data) {
        return ("{\"schema_version\": 1, \"event_type\": \"" + type + "\", "
                + "\"timestamp\": \"2026-01-01T00:00:00Z\", \"vehicle_id\": \"MT-1\", "
                + "\"municipality\": \"Lisbon\", \"data\": " + data + "}").getBytes();
    }
}
