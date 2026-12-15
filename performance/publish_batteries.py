import os

import paho.mqtt.client as mqtt

from simulator.config import SimulatorConfig
from simulator.publisher import TelemetryPublisher
from simulator.registry import fetch_registry

def main():
    config = SimulatorConfig.from_env()
    vehicles, _ = fetch_registry(config.registry_url, config.registry_api_key)
    prefix = os.getenv("PERF_SERIAL_PREFIX", "PERF-")
    level = float(os.getenv("PERF_BATTERY_LEVEL", "95"))
    targets = [vehicle for vehicle in vehicles if vehicle.serial.startswith(prefix)]
    if not targets:
        raise ValueError(f"No registered vehicles match prefix {prefix}")

    broker_host = os.getenv("MQTT_HOST", "localhost")
    broker_port = int(os.getenv("MQTT_PORT", "1883"))
    username = os.getenv("MQTT_USERNAME", "simulator")
    password = os.getenv("MQTT_PASSWORD", "")
    client = mqtt.Client(mqtt.CallbackAPIVersion.VERSION2)
    publisher = TelemetryPublisher(client, broker_host, broker_port, username=username, password=password)
    publisher.connect()
    try:
        for vehicle in targets:
            delivery = publisher.publish(vehicle, "battery", {"battery_level": level})
            delivery.wait_for_publish(timeout=10)
            if not delivery.is_published():
                raise RuntimeError(f"MQTT broker did not acknowledge battery for {vehicle.serial}")
        print(f"Published battery telemetry for {len(targets)} performance vehicles")
    finally:
        publisher.close()


if __name__ == "__main__":
    main()
