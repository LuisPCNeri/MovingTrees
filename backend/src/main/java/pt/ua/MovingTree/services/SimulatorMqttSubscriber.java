package pt.ua.MovingTree.services;

import jakarta.annotation.PreDestroy;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended;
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
public class SimulatorMqttSubscriber {
    private static final Logger LOGGER = LoggerFactory.getLogger(SimulatorMqttSubscriber.class);
    private final SimulatorTelemetryHandler telemetryHandler;
    private final String brokerUrl;
    private final String username;
    private final String password;
    private MqttClient client;

    public SimulatorMqttSubscriber(
            SimulatorTelemetryHandler telemetryHandler,
            @Value("${telemetry.mqtt.host}") String host,
            @Value("${telemetry.mqtt.port}") int port,
            @Value("${telemetry.mqtt.username}") String username,
            @Value("${telemetry.mqtt.password}") String password) {
        this.telemetryHandler = telemetryHandler;
        this.brokerUrl = "tcp://" + host + ":" + port;
        this.username = username;
        this.password = password;
    }

    @Scheduled(fixedDelayString = "${telemetry.mqtt.retry-delay-ms:5000}")
    public synchronized void maintainSubscription() {
        try {
            if (client == null) {
                client = new MqttClient(brokerUrl, MqttClient.generateClientId());
                client.setCallback(new BatteryCallback());
            }
            if (!client.isConnected()) {
                MqttConnectOptions options = new MqttConnectOptions();
                options.setAutomaticReconnect(true);
                options.setCleanSession(true);
                options.setUserName(username);
                options.setPassword(password.toCharArray());
                client.connect(options);
            }
        } catch (MqttException exception) {
            LOGGER.warn("Unable to connect to simulator telemetry broker at {}", brokerUrl, exception);
        }
    }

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
            LOGGER.warn("Unable to close simulator telemetry connection", exception);
        }
    }

    private final class BatteryCallback implements MqttCallbackExtended {
        @Override
        public void connectComplete(boolean reconnect, String serverURI) {
            try {
                client.subscribe("telemetry/+/+", 1);
                LOGGER.info("Subscribed to simulator telemetry at {}", serverURI);
            } catch (MqttException exception) {
                LOGGER.warn("Unable to subscribe to simulator telemetry at {}", serverURI, exception);
            }
        }

        @Override
        public void connectionLost(Throwable cause) {
            LOGGER.warn("Simulator telemetry connection was lost", cause);
        }

        @Override
        public void messageArrived(String topic, MqttMessage message) {
            telemetryHandler.acceptBatteryEvent(topic, message.getPayload());
        }

        @Override
        public void deliveryComplete(org.eclipse.paho.client.mqttv3.IMqttDeliveryToken token) {
        }
    }
}
