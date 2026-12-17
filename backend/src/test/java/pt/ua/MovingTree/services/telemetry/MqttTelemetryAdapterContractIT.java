package pt.ua.MovingTree.services.telemetry;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.nio.charset.StandardCharsets;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.junit.jupiter.api.AfterEach;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.ObjectMapper;

class MqttTelemetryAdapterContractIT extends TelemetrySourceContract {
    private static final String TOPIC = "telemetry/Lisbon/MT-1";
    private static final String VALID = "{\"schema_version\": 1, \"event_type\": \"battery\", "
            + "\"timestamp\": \"2026-01-01T00:00:00Z\", \"vehicle_id\": \"MT-1\", "
            + "\"municipality\": \"Lisbon\", \"data\": {\"battery_level\": 42}}";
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

    private MqttClient publisher;

    @Override
    protected TelemetrySource createSource() {
        return new MqttTelemetryAdapter(
                new TelemetryMessageParser(new ObjectMapper()),
                MOSQUITTO.getHost(),
                MOSQUITTO.getMappedPort(1883),
                "",
                "",
                new SimpleMeterRegistry());
    }

    @Override
    protected void sendValidBatteryEvent() {
        publish(VALID);
    }

    @Override
    protected void sendMalformedEvent() {
        publish("{not-json");
    }

    private void publish(String payload) {
        try {
            if (publisher == null) {
                publisher = new MqttClient(
                        "tcp://" + MOSQUITTO.getHost() + ":" + MOSQUITTO.getMappedPort(1883),
                        MqttClient.generateClientId());
                publisher.connect(new MqttConnectOptions());
            }
            MqttMessage message = new MqttMessage(payload.getBytes(StandardCharsets.UTF_8));
            message.setQos(1);
            publisher.publish(TOPIC, message);
        } catch (MqttException exception) {
            throw new IllegalStateException(exception);
        }
    }

    @AfterEach
    void closePublisher() throws MqttException {
        if (publisher != null && publisher.isConnected()) {
            publisher.disconnect();
            publisher.close();
            publisher = null;
        }
    }
}
