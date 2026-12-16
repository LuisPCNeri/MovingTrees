package pt.ua.MovingTree.services.telemetry;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PreDestroy;
import java.time.Instant;
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken;
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "telemetry.mqtt.enabled", havingValue = "true")
public class MqttTelemetryAdapter implements TelemetrySource {
    private static final Logger LOGGER = LoggerFactory.getLogger(MqttTelemetryAdapter.class);

    private final TelemetryMessageParser parser;
    private final String brokerUrl;
    private final String username;
    private final String password;
    private final MeterRegistry meterRegistry;
    private TelemetryEventSink sink;
    private volatile MqttClient client;

    public MqttTelemetryAdapter(
            TelemetryMessageParser parser,
            @Value("${telemetry.mqtt.host}") String host,
            @Value("${telemetry.mqtt.port}") int port,
            @Value("${telemetry.mqtt.username:}") String username,
            @Value("${telemetry.mqtt.password:}") String password,
            MeterRegistry meterRegistry) {
        this.parser = parser;
        this.brokerUrl = "tcp://" + host + ":" + port;
        this.username = username;
        this.password = password;
        this.meterRegistry = meterRegistry;
        Gauge.builder("movingtrees.mqtt.connected", this, adapter -> adapter.isConnected() ? 1 : 0)
                .description("Whether the backend is connected to the MQTT telemetry broker")
                .register(meterRegistry);
    }

    public String brokerUrl() {
        return brokerUrl;
    }

    public boolean isConnected() {
        MqttClient current = client;
        return current != null && current.isConnected();
    }

    @Override
    public synchronized void start(TelemetryEventSink sink) {
        this.sink = sink;
        maintainConnection();
    }

    @Scheduled(fixedDelayString = "${telemetry.mqtt.retry-delay-ms:5000}")
    public synchronized void maintainConnection() {
        if (sink == null) {
            return;
        }
        try {
            if (client == null) {
                client = new MqttClient(brokerUrl, MqttClient.generateClientId());
                client.setCallback(new TelemetryCallback());
            }
            if (!client.isConnected()) {
                MqttConnectOptions options = new MqttConnectOptions();
                options.setAutomaticReconnect(true);
                options.setCleanSession(true);
                if (username != null && !username.isBlank()) {
                    options.setUserName(username);
                    options.setPassword(password == null ? new char[0] : password.toCharArray());
                }
                client.connect(options);
                client.subscribe("telemetry/+/+", 1);
            }
        } catch (MqttException exception) {
            recordMessage("connect_failure");
            LOGGER.warn("Unable to connect to telemetry broker at {}", brokerUrl, exception);
        }
    }

    @Override
    @PreDestroy
    public synchronized void close() {
        if (client == null) {
            return;
        }
        try {
            if (client.isConnected()) {
                client.disconnect();
            }
            client.close();
        } catch (MqttException exception) {
            LOGGER.warn("Unable to close telemetry connection", exception);
        } finally {
            client = null;
            sink = null;
        }
    }

    private void handleMessage(String topic, MqttMessage message) {
        TelemetryEventSink currentSink = sink;
        if (currentSink == null) {
            return;
        }
        parser.parse(topic, message.getPayload(), Instant.now()).ifPresentOrElse(
                event -> {
                    try {
                        currentSink.onEvent(event);
                        recordMessage("processed");
                    } catch (RuntimeException exception) {
                        recordMessage("processing_error");
                        LOGGER.warn("Unable to process telemetry message on {}", topic, exception);
                    }
                },
                () -> {
                    recordMessage("parse_failed");
                    LOGGER.debug("Discarding malformed or future-dated telemetry message on {}", topic);
                });
    }

    private void recordMessage(String result) {
        Counter.builder("movingtrees.mqtt.messages")
                .description("MQTT telemetry messages handled by the backend adapter")
                .tag("result", result)
                .register(meterRegistry)
                .increment();
    }

    private final class TelemetryCallback implements MqttCallbackExtended {
        @Override
        public void connectComplete(boolean reconnect, String serverURI) {
            try {
                client.subscribe("telemetry/+/+", 1);
                LOGGER.info("Subscribed to telemetry at {}", serverURI);
            } catch (MqttException exception) {
                LOGGER.warn("Unable to subscribe to telemetry at {}", serverURI, exception);
            }
        }

        @Override
        public void connectionLost(Throwable cause) {
            LOGGER.warn("Telemetry connection was lost", cause);
        }

        @Override
        public void messageArrived(String topic, MqttMessage message) {
            handleMessage(topic, message);
        }

        @Override
        public void deliveryComplete(IMqttDeliveryToken token) {
        }
    }
}
