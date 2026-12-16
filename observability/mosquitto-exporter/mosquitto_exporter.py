import os
import signal
import threading

import paho.mqtt.client as mqtt

from simulator.metrics import Metrics, MetricsServer

TOPIC_METRICS = {
    "clients/connected": "mosquitto_clients_connected",
    "clients/total": "mosquitto_clients_total",
    "messages/received": "mosquitto_messages_received_total",
    "messages/sent": "mosquitto_messages_sent_total",
    "messages/stored": "mosquitto_messages_stored",
    "subscriptions/count": "mosquitto_subscriptions_count",
    "retained messages/count": "mosquitto_retained_messages_count",
    "bytes/received": "mosquitto_bytes_received_total",
    "bytes/sent": "mosquitto_bytes_sent_total",
    "publish/messages/dropped": "mosquitto_publish_dropped_total",
    "uptime": "mosquitto_uptime_seconds",
}


def parse_number(value):
    try:
        return int(value)
    except ValueError:
        return float(value)


class MosquittoExporter:
    def __init__(self, metrics):
        self.metrics = metrics
        self.metrics.set("mosquitto_up", 0)

    def on_connect(self, client, _userdata, _flags, reason_code, _properties):
        if reason_code == 0:
            self.metrics.set("mosquitto_up", 1)
            client.subscribe("$SYS/#")
        else:
            self.metrics.set("mosquitto_up", 0)

    def on_disconnect(self, _client, _userdata, _flags, _reason_code, _properties):
        self.metrics.set("mosquitto_up", 0)

    def on_message(self, _client, _userdata, message):
        suffix = message.topic.removeprefix("$SYS/broker/")
        metric = TOPIC_METRICS.get(suffix)
        if metric is None:
            return
        try:
            value = parse_number(message.payload.decode("utf-8").strip())
        except (UnicodeDecodeError, ValueError):
            return
        self.metrics.set(metric, value)


def main():
    broker_host = os.getenv("MQTT_HOST", "broker")
    broker_port = int(os.getenv("MQTT_PORT", "1883"))
    username = os.getenv("MQTT_USERNAME", "viewer")
    password = os.getenv("MQTT_PASSWORD", "")
    metrics_port = int(os.getenv("METRICS_PORT", "9101"))

    metrics = Metrics()
    exporter = MosquittoExporter(metrics)
    server = MetricsServer(metrics, metrics_port)
    server.start()

    client = mqtt.Client(mqtt.CallbackAPIVersion.VERSION2)
    client.username_pw_set(username, password)
    client.reconnect_delay_set(min_delay=1, max_delay=30)
    client.on_connect = exporter.on_connect
    client.on_disconnect = exporter.on_disconnect
    client.on_message = exporter.on_message
    client.connect_async(broker_host, broker_port, 60)
    client.loop_start()

    stopped = threading.Event()
    signal.signal(signal.SIGTERM, lambda *_: stopped.set())
    signal.signal(signal.SIGINT, lambda *_: stopped.set())
    try:
        while not stopped.wait(1):
            pass
    finally:
        client.disconnect()
        client.loop_stop()
        server.stop()


if __name__ == "__main__":
    main()
