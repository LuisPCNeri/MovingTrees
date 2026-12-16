import json
import os
import queue
import socket
import subprocess
import sys
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

import paho.mqtt.client as mqtt
import pytest
from jsonschema import Draft202012Validator, FormatChecker


ROOT = Path(__file__).resolve().parents[2]
REGISTRY_API_KEY = "test-registry-api-key"
FLEET_SNAPSHOT = {
    "vehicles": [
        {
            "serial": f"MT-EB-{index:02d}",
            "municipality": "demo-municipality",
            "hub": "central-hub",
            "batteryCapacityWh": 450 + index * 25,
        }
        for index in range(1, 11)
    ]
    + [
        {
            "serial": f"MT-CB-{index:02d}",
            "municipality": "demo-municipality",
            "hub": "botanical-hub",
            "batteryCapacityWh": 675 + index * 25,
        }
        for index in range(1, 11)
    ],
    "hubs": [
        {
            "municipality": "demo-municipality",
            "hub": "central-hub",
            "latitude": 38.7223,
            "longitude": -9.1393,
        },
        {
            "municipality": "demo-municipality",
            "hub": "botanical-hub",
            "latitude": 38.7238,
            "longitude": -9.1358,
        },
    ],
}
REGISTERED_SERIALS = [
    vehicle["serial"] for vehicle in FLEET_SNAPSHOT["vehicles"]
]
SCHEMA_PATH = ROOT / "schemas" / "telemetry-event.schema.json"
SCHEMA_VALIDATOR = Draft202012Validator(
    json.loads(SCHEMA_PATH.read_text(encoding="utf-8")),
    format_checker=FormatChecker(),
)


@pytest.fixture(scope="module")
def registry_server():
    class Handler(BaseHTTPRequestHandler):
        def do_GET(self):
            if self.path != "/internal/simulator/fleet":
                self.send_error(404)
                return
            if self.headers.get("X-Simulator-Api-Key") != REGISTRY_API_KEY:
                self.send_error(401)
                return
            body = json.dumps(FLEET_SNAPSHOT).encode()
            self.send_response(200)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)

        def log_message(self, format, *args):
            return

    server = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
    thread = threading.Thread(target=server.serve_forever, daemon=True)
    thread.start()
    try:
        yield f"http://127.0.0.1:{server.server_port}/internal/simulator/fleet"
    finally:
        server.shutdown()
        thread.join()
        server.server_close()


def compose_environment():
    environment = os.environ.copy()
    environment.update(
        MQTT_SIMULATOR_PASSWORD="demo-simulator-password",
        MQTT_VIEWER_PASSWORD="demo-viewer-password",
        SIMULATOR_API_KEY=REGISTRY_API_KEY,
    )
    return environment


@pytest.fixture(scope="module")
def mosquitto():
    project = f"mt165-test-{os.getpid()}"
    compose = ["docker", "compose", "-p", project, "-f", str(ROOT / "compose.yaml")]
    environment = compose_environment()
    subprocess.run(
        [*compose, "up", "-d", "broker"],
        cwd=ROOT,
        env=environment,
        check=True,
        stdout=subprocess.DEVNULL,
    )
    try:
        deadline = time.monotonic() + 30
        while time.monotonic() < deadline:
            try:
                with socket.create_connection(("127.0.0.1", 1883), timeout=0.2):
                    break
            except OSError:
                time.sleep(0.2)
        else:
            pytest.fail("Mosquitto did not start in time")
        yield
    finally:
        subprocess.run(
            [*compose, "down", "--volumes", "--remove-orphans"],
            cwd=ROOT,
            env=environment,
            check=False,
            stdout=subprocess.DEVNULL,
        )


def collect_run(vehicle_count, mosquitto, registry_server):
    messages = queue.Queue()
    connected = threading.Event()

    def on_connect(client, userdata, flags, reason_code, properties):
        if reason_code == 0:
            client.subscribe("telemetry/#")
            connected.set()

    def on_message(client, userdata, message):
        messages.put((time.monotonic(), message.topic, json.loads(message.payload)))

    subscriber = mqtt.Client(mqtt.CallbackAPIVersion.VERSION2)
    subscriber.username_pw_set("viewer", "demo-viewer-password")
    subscriber.on_connect = on_connect
    subscriber.on_message = on_message
    subscriber.connect("127.0.0.1", 1883)
    subscriber.loop_start()
    assert connected.wait(5)

    environment = os.environ.copy()
    environment.update(
        PUBLISH_RATE="8",
        VEHICLE_COUNT=str(vehicle_count),
        MQTT_HOST="127.0.0.1",
        MQTT_PORT="1883",
        MQTT_USERNAME="simulator",
        MQTT_PASSWORD="demo-simulator-password",
        FAULT_PROBABILITY="0",
        SIMULATOR_REGISTRY_URL=registry_server,
        SIMULATOR_API_KEY=REGISTRY_API_KEY,
    )
    process = subprocess.Popen(
        [sys.executable, "-m", "simulator"],
        cwd=ROOT,
        env=environment,
        stdout=subprocess.DEVNULL,
        stderr=subprocess.PIPE,
        text=True,
    )

    try:
        started = time.monotonic()
        time.sleep(8)
        process.terminate()
        _, stderr = process.communicate(timeout=5)
        assert process.returncode == 0, stderr
    finally:
        if process.poll() is None:
            process.kill()
            process.wait()
        subscriber.disconnect()
        subscriber.loop_stop()

    received = []
    while not messages.empty():
        received.append(messages.get_nowait())

    timestamps = [timestamp for timestamp, _, _ in received if timestamp >= started]
    vehicle_ids = {payload["vehicle_id"] for _, _, payload in received}
    event_types = {payload["event_type"] for _, _, payload in received}
    for _, topic, payload in received:
        SCHEMA_VALIDATOR.validate(payload)
        assert topic == f"telemetry/{payload['municipality']}/{payload['vehicle_id']}"
    return timestamps, vehicle_ids, event_types


def test_unauthorized_client_is_rejected(mosquitto):
    response = queue.Queue(maxsize=1)

    def on_connect(client, userdata, flags, reason_code, properties):
        response.put(reason_code == 0)

    client = mqtt.Client(mqtt.CallbackAPIVersion.VERSION2)
    client.username_pw_set("unauthorized", "incorrect-password")
    client.on_connect = on_connect
    client.connect("127.0.0.1", 1883)
    client.loop_start()
    try:
        assert response.get(timeout=5) is False
    finally:
        client.disconnect()
        client.loop_stop()


def test_one_shot_fault_injection_publishes_the_requested_fault(mosquitto, registry_server):
    messages = queue.Queue()
    connected = threading.Event()

    def on_connect(client, userdata, flags, reason_code, properties):
        if reason_code == 0:
            client.subscribe("telemetry/#")
            connected.set()

    def on_message(client, userdata, message):
        messages.put((message.topic, json.loads(message.payload)))

    subscriber = mqtt.Client(mqtt.CallbackAPIVersion.VERSION2)
    subscriber.username_pw_set("viewer", "demo-viewer-password")
    subscriber.on_connect = on_connect
    subscriber.on_message = on_message
    subscriber.connect("127.0.0.1", 1883)
    subscriber.loop_start()
    try:
        assert connected.wait(5)
        environment = os.environ.copy()
        environment.update(
            PUBLISH_RATE="1",
            VEHICLE_COUNT="1",
            FAULT_PROBABILITY="0",
            MQTT_HOST="127.0.0.1",
            MQTT_PORT="1883",
            MQTT_USERNAME="simulator",
            MQTT_PASSWORD="demo-simulator-password",
            SIMULATOR_REGISTRY_URL=registry_server,
            SIMULATOR_API_KEY=REGISTRY_API_KEY,
        )
        result = subprocess.run(
            [
                sys.executable,
                "-m",
                "simulator",
                "--inject-fault",
                "MT-EB-07",
                "motor_overheat",
                "critical",
            ],
            cwd=ROOT,
            env=environment,
            capture_output=True,
            text=True,
            timeout=15,
        )

        assert result.returncode == 0, result.stderr
        topic, payload = messages.get(timeout=5)
        SCHEMA_VALIDATOR.validate(payload)
        assert topic == "telemetry/demo-municipality/MT-EB-07"
        assert payload["event_type"] == "fault"
        assert payload["vehicle_id"] == "MT-EB-07"
        assert payload["data"] == {
            "fault_type": "motor_overheat",
            "severity": "critical",
        }
    finally:
        subscriber.disconnect()
        subscriber.loop_stop()


def test_simulator_keeps_publishing_after_registry_becomes_unavailable(mosquitto):
    request_count = [0]

    snapshot = {
        "vehicles": [
            {
                "serial": "MT-EB-01",
                "municipality": "offline-test-municipality",
                "hub": "central-hub",
                "batteryCapacityWh": 500,
            }
        ],
        "hubs": [
            {
                "municipality": "offline-test-municipality",
                "hub": "central-hub",
                "latitude": 38.7223,
                "longitude": -9.1393,
            },
            {
                "municipality": "offline-test-municipality",
                "hub": "north-hub",
                "latitude": 38.7300,
                "longitude": -9.1400,
            }
        ],
    }

    class Handler(BaseHTTPRequestHandler):
        def do_GET(self):
            request_count[0] += 1
            body = json.dumps(snapshot).encode()
            self.send_response(200)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)

        def log_message(self, format, *args):
            return

    registry        = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
    registry_thread = threading.Thread(target=registry.serve_forever, daemon=True)
    registry_thread.start()

    messages  = queue.Queue()
    connected = threading.Event()

    def on_connect(client, userdata, flags, reason_code, properties):

        if reason_code == 0:
            client.subscribe("telemetry/#")
            connected.set()

    def on_message(client, userdata, message):
        messages.put((message.topic, json.loads(message.payload)))

    subscriber = mqtt.Client(mqtt.CallbackAPIVersion.VERSION2)
    subscriber.username_pw_set("viewer", "demo-viewer-password")
    subscriber.on_connect = on_connect
    subscriber.on_message = on_message
    subscriber.connect("127.0.0.1", 1883)
    subscriber.loop_start()
    process = None

    try:
        assert connected.wait(5)
        environment = os.environ.copy()
        environment.update(PUBLISH_RATE="8", VEHICLE_COUNT="1", MQTT_HOST="127.0.0.1", MQTT_PORT="1883", MQTT_USERNAME="simulator", 
                           MQTT_PASSWORD="demo-simulator-password", FAULT_PROBABILITY="0", 
                           SIMULATOR_REGISTRY_URL=( f"http://127.0.0.1:{registry.server_port}/internal/simulator/fleet"),
                           SIMULATOR_API_KEY=REGISTRY_API_KEY,
                           )

        process = subprocess.Popen( 
            [sys.executable, "-m", "simulator"], 
            cwd    = ROOT,
            env    = environment,
            stdout = subprocess.DEVNULL,
            stderr = subprocess.PIPE,
            text   = True,
        )

        try:
            first_topic, first_payload = messages.get(timeout=10)
        except queue.Empty:
            process.terminate()

            _, stderr = process.communicate(timeout=5)
            pytest.fail( "Simulator did not publish its first telemetry event " f"(exit code {process.returncode}):\n{stderr}")

        SCHEMA_VALIDATOR.validate(first_payload)
        assert first_topic == ("telemetry/offline-test-municipality/MT-EB-01")

        registry.shutdown()
        registry_thread.join()
        registry.server_close()

        second_topic, second_payload = messages.get(timeout=5)
        SCHEMA_VALIDATOR.validate(second_payload)

        assert second_topic == first_topic
        assert second_payload["municipality"] == first_payload["municipality"]
        assert request_count[0] == 1

    finally:
        if process is not None and process.poll() is None:
            process.terminate()
            _, stderr = process.communicate(timeout=5)
            assert process.returncode == 0, stderr

        subscriber.disconnect()
        subscriber.loop_stop()

        if registry_thread.is_alive():

            registry.shutdown()
            registry_thread.join()
            registry.server_close()


@pytest.mark.requirements("MT-43")
def test_configured_rate_and_fleet_size_apply_after_restart(mosquitto, registry_server):
    first_run, first_fleet, first_types = collect_run(10, mosquitto, registry_server)
    second_run, second_fleet, second_types = collect_run(20, mosquitto, registry_server)

    assert len(first_run) == pytest.approx(64, rel=0.25)
    assert first_fleet == set(REGISTERED_SERIALS[:10])
    assert first_types == {"gps", "battery", "lock"}
    assert len(second_run) == pytest.approx(64, rel=0.25)
    assert second_fleet == set(REGISTERED_SERIALS[:20])
    assert second_types == {"gps", "battery", "lock"}
    assert first_fleet | second_fleet <= set(REGISTERED_SERIALS)
