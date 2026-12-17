package pt.ua.MovingTree.services.telemetry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.utility.DockerImageName;
import pt.ua.MovingTree.support.PostgresIntegrationTest;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
class TelemetryMqttTimescaleIT extends PostgresIntegrationTest {
    private static final GenericContainer<?> MOSQUITTO = new GenericContainer<>(
            DockerImageName.parse("eclipse-mosquitto:2"))
            .withExposedPorts(1883)
            .withCopyToContainer(
                    Transferable.of("listener 1883\nallow_anonymous true\n"),
                    "/mosquitto/config/mosquitto.conf")
            .withCommand("mosquitto", "-c", "/mosquitto/config/mosquitto.conf");

    static {
        MOSQUITTO.start();
    }

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Stores an MQTT telemetry event in TimescaleDB")
    void storesMqttEventInTimescale() throws Exception {
        String municipality = "mqtt-it-" + UUID.randomUUID();
        String serial = "MQTT-" + UUID.randomUUID();
        insertVehicle(municipality, serial);

        MqttTelemetryAdapter adapter = new MqttTelemetryAdapter(
                new TelemetryMessageParser(new ObjectMapper()),
                MOSQUITTO.getHost(),
                MOSQUITTO.getMappedPort(1883),
                "",
                "",
                new SimpleMeterRegistry());
        adapter.start(event -> jdbc.update("""
                insert into telemetry_event
                    (vehicle_id, municipality_id, event_type, payload, event_time, received_at)
                select v.id, v.municipality_id, ?, ?::jsonb, ?, ?
                from vehicle v where v.unique_serial = ?
                """, event.type().name(),
                "{\"battery_level\": 42}",
                java.sql.Timestamp.from(event.eventTime()),
                java.sql.Timestamp.from(event.receivedTime()),
                event.vehicleSerial()));
        try {
            publish(municipality, serial);
            assertTrue(awaitRows(serial), "telemetry row was not stored");
            assertEquals(1, countRows(serial));
        } finally {
            adapter.close();
        }
    }

    private void insertVehicle(String municipality, String serial) {
        long municipalityId = jdbc.queryForObject(
                "insert into municipality (name) values (?) returning id", Long.class, municipality);
        long typeId = jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, 500, 100, 60, ?) returning id
                """, Long.class, "type-" + serial, municipalityId);
        long hubId = jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude)
                values (?, ?, 0, 0) returning id
                """, Long.class, municipalityId, "hub-" + serial);
        jdbc.update("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values (?, ?, ?, 'AVAILABLE', ?)
                """, serial, typeId, hubId, municipalityId);
    }

    private void publish(String municipality, String serial) throws Exception {
        String payload = "{\"schema_version\": 1, \"event_type\": \"battery\", "
                + "\"timestamp\": \"" + Instant.now() + "\", \"vehicle_id\": \"" + serial + "\", "
                + "\"municipality\": \"" + municipality + "\", \"data\": {\"battery_level\": 42}}";
        try (MqttClient client = new MqttClient(
                "tcp://" + MOSQUITTO.getHost() + ":" + MOSQUITTO.getMappedPort(1883),
                MqttClient.generateClientId())) {
            client.connect(new MqttConnectOptions());
            client.publish("telemetry/" + municipality + "/" + serial,
                    new MqttMessage(payload.getBytes(StandardCharsets.UTF_8)));
            client.disconnect();
        }
    }

    private boolean awaitRows(String serial) throws InterruptedException {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(5));
        while (Instant.now().isBefore(deadline)) {
            if (countRows(serial) > 0) {
                return true;
            }
            Thread.sleep(100);
        }
        return false;
    }

    private int countRows(String serial) {
        return jdbc.queryForObject("""
                select count(*) from telemetry_event e
                join vehicle v on v.id = e.vehicle_id
                where v.unique_serial = ?
                """, Integer.class, serial);
    }
}
