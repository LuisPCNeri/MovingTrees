# Telemetry simulator

Run the project services, simulator, and Mosquitto with `docker compose up --build`.

| Environment variable | Default | Meaning |
| --- | ---: | --- |
| `PUBLISH_RATE` | `1` | Positive, finite number of events per second across the whole fleet |
| `VEHICLE_COUNT` | `10` | Positive integer number of simulated vehicles |
| `FAULT_PROBABILITY` | `0.01` | Probability from 0 to 1 per vehicle fault-generator tick |
| `SIMULATOR_REGISTRY_URL` | `http://localhost:8080/internal/simulator/fleet` | Backend fleet registry endpoint |
| `SIMULATOR_API_KEY` | Required in `.env` | Shared key for the backend registry endpoint |
| `METRICS_PORT` | `0` (disabled) | HTTP port exposing Prometheus metrics at `/metrics`; `0` disables the endpoint |
| `MQTT_SIMULATOR_PASSWORD` | Required in `.env` | MQTT password for publishing telemetry |
| `MQTT_VIEWER_PASSWORD` | Required in `.env` | MQTT password for read-only telemetry subscribers |

Set the variables before starting or restarting the simulator container to
apply new values. Invalid values prevent the simulator from starting.
Vehicles and hub coordinates are fetched from the backend's PostgreSQL-backed
registry at startup. Vehicle serials must be unique, every vehicle must have a
valid hub, and the configured vehicle count cannot exceed the registered fleet.

Events use `telemetry/<municipality>/<serial>` and are validated against
`schemas/telemetry-event.schema.json` before publishing. Copy `.env.example` to
`.env` and replace the placeholders; Mosquitto generates its password file at
container startup from `MQTT_SIMULATOR_PASSWORD` and `MQTT_VIEWER_PASSWORD`.
Do not commit `.env` or a generated password file.
In Docker Compose, the backend subscribes to this topic and keeps each vehicle's
latest battery reading in memory for reservation checks; telemetry events do not
cause per-event database writes.

GPS advances at 4 m/s and dwells at each hub for 60 seconds. Battery starts at a
seedable random level from 50–100% of each vehicle’s configured capacity, drains
10 Wh per kilometre while moving, and charges at 360 W while at a hub. Vehicles
start locked, unlock when movement begins, and lock once when arriving at a hub.
Faults occur at the configured probability per vehicle tick. Severity is tied
to the fault type: brake failures are always critical, GPS failures are low or
medium, lock failures are medium or high, and motor/battery failures are high or
critical.

Install the pinned dependencies and run tests from `simulator/`:

```sh
python -m pip install -r requirements.txt -r requirements-dev.txt
python -m pytest
```

The MQTT integration test requires Docker Compose and uses a temporary
Mosquitto service.
