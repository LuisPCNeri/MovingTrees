# MovingTrees observability

This document explains the optional monitoring stack committed under
observability/. It covers why the stack exists, where each asset lives, what
it measures, how the data flows from the application to the dashboards and
alerts, when to use it, and how to run and maintain it. The SLO definitions and
the enforced k6 thresholds remain documented in
[docs/slo.md](../docs/slo.md).

## Why

The k6 performance suite in performance/ verifies the critical flows in a
controlled load test, but it does not continuously show what the running stack
is doing during local development, manual end-to-end runs, or performance
debugging. The observability stack closes that gap by:

- exposing the same SLO signals as runtime metrics (API error ratio, API
  latency by endpoint class, telemetry reception delay);
- showing telemetry and MQTT ingestion health, including rejected events,
  malformed messages and broker connectivity;
- exposing infrastructure health for the backend, PostgreSQL/TimescaleDB,
  NGINX, Mosquitto and the simulator;
- evaluating Prometheus recording and alerting rules against the **Real** SLO
  baseline from docs/slo.md;
- routing alerts to a local webhook sink and providing Grafana dashboards for
  investigation.

The stack is an optional Compose overlay. Running docker compose up --build
without the overlay keeps the normal application startup unchanged and leaves
the simulator metrics server disabled (METRICS_PORT=0).

## Where

### Repository layout

```text
observability/
├── observability.md                  # This guide
├── compose.observability.yaml        # Compose overlay and monitoring services
├── alertmanager/
│   └── alertmanager.yml              # Alert routing to the local webhook
├── alert-receiver/
│   └── alert_receiver.py             # Local HTTP sink for Alertmanager payloads
├── mosquitto-exporter/
│   └── mosquitto_exporter.py         # Exports Mosquitto $SYS topics as Prometheus metrics
├── prometheus/
│   ├── prometheus.yml                # Scrape jobs, rule files and Alertmanager target
│   └── rules/
│       ├── slo-recording.yml         # Recording rules for SLO ratios, quantiles and delay
│       └── alerts.yml                # SLO, telemetry and availability alert rules
└── grafana/
    ├── provisioning/
    │   ├── datasources/prometheus.yml
    │   └── dashboards/dashboards.yml
    └── dashboards/
        ├── movingtrees-slo.json
        ├── movingtrees-backend.json
        ├── movingtrees-telemetry.json
        └── movingtrees-infrastructure.json
```

Supporting integration points outside this directory:

- scripts/run-observability.sh starts the base Compose stack with the
  observability overlay.
- backend/ contains Spring Boot Actuator, Micrometer, the API SLO filter,
  business metrics aspect, MQTT health indicator and SLO info contributor.
- simulator/ contains the standard-library Prometheus metrics endpoint
  (simulator/metrics.py) and METRICS_PORT configuration.
- frontend/nginx.conf exposes an internal /nginx_status server on port
  8081 for the NGINX exporter.
- mosquitto/acl allows the viewer account to read $SYS/# in addition to
  telemetry/#.
- The root Dockerfile includes the simulator image used by the Mosquitto
  exporter so the exporter can reuse simulator.metrics.

### Runtime topology and ports

```text
                 ┌──────────────────────────────┐
                 │          Prometheus          │
                 │  scrape :9090, rules :15s    │
                 └───────┬──────────────┬───────┘
   scrapes               │              │ fires alerts
   /actuator/prometheus  │              ▼
┌──────────────┐         │       ┌──────────────┐      ┌──────────────┐
│ backend:8080 │─────────┘       │ Alertmanager │─────▶│alert-receiver│
└──────┬───────┘                 │    :9093     │      │    :5001     │
       │                         └──────────────┘      └──────────────┘
       │ uses
┌──────────────┐    ┌──────────────┐    ┌──────────────┐
│  database    │    │    broker    │    │  simulator   │
│ (TimescaleDB)│    │  (Mosquitto) │    │    :9102     │
└──────┬───────┘    └──────┬───────┘    └──────────────┘
       │                   │
┌──────▼───────┐    ┌──────▼────────────┐
│postgres-exptr│    │ mosquitto-exporter │
│    :9187     │    │       :9101        │
└──────────────┘    └───────────────────┘

┌──────────────┐    ┌──────────────────┐    ┌──────────────┐
│   frontend   │───▶│  nginx-exporter  │    │   Grafana    │
│:8080/:8081   │    │      :9113       │    │ :3000 (3001) │
└──────────────┘    └──────────────────┘    └──────────────┘
```

Host-published endpoints when the overlay is active:

| Service | Host URL / port | Purpose |
| --- | --- | --- |
| Grafana | <http://localhost:3001> | Dashboards; default local login admin / movingtrees |
| Prometheus | <http://localhost:9090> | PromQL, targets, recording and alert rules |
| Alertmanager | <http://localhost:9093> | Alert grouping, routing and silence UI |
| Alert receiver | <http://localhost:5001/alerts> | Local webhook sink; GET returns received payloads |
| Backend | <http://localhost:8081> | Application; Actuator is reachable directly in local development |
| Frontend/NGINX | <http://localhost:3000> | SPA and /api proxy |
| PostgreSQL/TimescaleDB | localhost:5433 | Database |
| Mosquitto | localhost:1883 | MQTT broker |

Internal-only endpoints on the Compose network: backend 8080, NGINX
8080 (application) and 8081 (/nginx_status), postgres-exporter 9187,
nginx-exporter 9113, Mosquitto exporter 9101, simulator metrics 9102
and Grafana container port 3000.

Named volumes prometheus_data, alertmanager_data and grafana_data keep
Prometheus TSDB, Alertmanager state and Grafana state between container
restarts. Removing the volumes resets that local state.

## What is monitored

### Backend Actuator and application metrics

backend/pom.xml includes spring-boot-starter-actuator and
micrometer-registry-prometheus. backend/src/main/resources/application.properties
configures the exposed endpoints and histogram buckets:

- GET /actuator/health and the liveness/readiness probe groups.
  MqttConnectionHealthIndicator adds broker connectivity when
  telemetry.mqtt.enabled=true.
- GET /actuator/info with the configured SLO thresholds under the slo
  detail (SloInfoContributor).
- GET /actuator/prometheus in Prometheus exposition format. Prometheus
  scrapes this endpoint from inside the Compose network; it should not be
  exposed publicly in a deployment.

Default Micrometer JVM, process, HTTP server, HikariCP and Logback metrics are
supplemented by custom metrics:

| Metric | Type | Labels | What it tells you |
| --- | --- | --- | --- |
| movingtrees_api_slo_duration_seconds | timer histogram | endpoint_class, method, route, status, outcome | Server-side request latency and 5xx/user-error classification for critical-flow endpoint classes |
| movingtrees_telemetry_events_total | counter | event_type, result | Telemetry accepted, duplicate, unknown-vehicle and municipality-mismatch outcomes |
| movingtrees_telemetry_reception_delay_seconds | timer histogram | event_type, municipality | Time between event timestamp and backend reception |
| movingtrees_mqtt_messages_total | counter | result | MQTT processed, parse-failed, processing-error and connect-failure outcomes |
| movingtrees_mqtt_connected | gauge | none | Whether the backend MQTT adapter is connected to Mosquitto |
| movingtrees_domain_events_total | counter | domain, action, operation labels | Reservations created/cancelled, trips started/ended, maintenance tickets, payments and occupancy recalculations/breaches |

ApiSloMetricsFilter records every non-/actuator request through
ApiEndpointClassifier. The classifier mirrors the k6 critical-flow selectors:

- auth: POST /auth/login
- read: GET /hubs, GET /hubs/{hubId}/vehicles, POST /recommendations
- write: POST /reservations/immediate, POST /reservations/{id}/cancel,
  POST /trips, POST /trips/{id}/end
- other: all remaining API routes, still counted in the global error ratio

BusinessMetricsAspect wraps the corresponding domain services and increments
movingtrees.domain.events only after successful service calls. Histograms
are enabled for http.server.requests, movingtrees.api.slo.duration and
movingtrees.telemetry.reception.delay, which allows Prometheus percentile
queries.

### Telemetry, MQTT and simulator

TelemetryEventProcessor records accepted, duplicate, unknown-vehicle and
municipality-mismatch outcomes and observes reception delay after parsing each
telemetry event. MqttTelemetryAdapter records message outcomes, tracks the
connected state and exposes the broker URL used by the health indicator.

The simulator exposes metrics only when METRICS_PORT is greater than 0.
The overlay sets METRICS_PORT=9102, making GET http://simulator:9102/metrics
available to Prometheus. The endpoint is implemented with the Python standard
library and publishes:

- simulator_up
- simulator_vehicles
- simulator_publish_rate
- simulator_fault_probability
- simulator_loop_iterations_total
- simulator_events_published_total{event_type,municipality}
- simulator_event_validation_failures_total{event_type}

telemetry.mqtt.enabled remains controlled by the normal Compose environment;
the observability overlay does not enable MQTT ingestion by itself. When the
backend uses MQTT, the viewer ACL permits the exporter to read $SYS/#.

### Infrastructure exporters

| Exporter / endpoint | Where | Metrics |
| --- | --- | --- |
| Spring Boot Actuator | backend:8080/actuator/prometheus | JVM, HTTP, HikariCP, custom SLO/domain/telemetry/MQTT metrics |
| postgres-exporter | postgres-exporter:9187 | PostgreSQL/TimescaleDB connections, transactions, database size, cache hit ratio, locks and deadlocks |
| nginx-prometheus-exporter | nginx-exporter:9113 | NGINX /nginx_status requests, active/accepted connections and connection states |
| mosquitto_exporter.py | mosquitto-exporter:9101 | mosquitto_clients_connected, mosquitto_clients_total, message/byte counters, stored messages, subscriptions, retained messages, dropped publications, uptime and mosquitto_up |
| Simulator MetricsServer | simulator:9102/metrics | Simulator configuration, loop iterations, published events and validation failures |

The Mosquitto exporter connects to broker:1883 as the viewer account,
subscribes to $SYS/#, translates selected $SYS/broker/... topics into
mosquitto_* gauges/counters and sets mosquitto_up to 0 on disconnect or
connection failure. Its image is built from the root Dockerfile with
PYTHONPATH=/app so it can import simulator.metrics without duplicating the
HTTP exposition implementation.

### Prometheus recording rules

Prometheus scrapes all jobs every 15 seconds and evaluates rules every 15
seconds (observability/prometheus/prometheus.yml). The recording rules in
observability/prometheus/rules/slo-recording.yml create reusable series:

| Recorded series | Definition |
| --- | --- |
| slo:api_throughput:5m | Sum of 5-minute rate of all API SLO timer counts |
| slo:api_error_ratio:5m | 5xx ratio over 5 minutes |
| slo:api_error_ratio:1h | 5xx ratio over 1 hour |
| slo:api_latency_p95_seconds:5m | p95 latency by endpoint_class |
| slo:api_latency_p99_seconds:5m | p99 latency by endpoint_class |
| slo:telemetry_reception_delay_seconds:5m | Average telemetry reception delay |
| slo:telemetry_reception_delay_p95_seconds:5m | p95 telemetry reception delay |

### Prometheus alert rules

Alert rules are defined in observability/prometheus/rules/alerts.yml. Their
thresholds mirror the **Real** SLO baseline and the application SLO values:

| Group | Alert | Condition | For | Severity |
| --- | --- | --- | --- | --- |
| SLO | ApiErrorRateHigh | 5m 5xx ratio > 1% with traffic | 5m | critical |
| SLO | ApiErrorBudgetBurnSlow | 1h 5xx ratio > 1% with traffic | 10m | warning |
| SLO | AuthLatencyP95High | auth p95 > 1.5s over 5m | 5m | warning |
| SLO | ReadLatencyP95High | read p95 > 300ms over 5m | 5m | warning |
| SLO | ReadLatencyP99High | read p99 > 800ms over 5m | 5m | warning |
| SLO | WriteLatencyP95High | write p95 > 600ms over 5m | 5m | warning |
| SLO | WriteLatencyP99High | write p99 > 1.5s over 5m | 5m | warning |
| SLO | TelemetryReceptionDelayHigh | average telemetry delay > 60s over 5m | 5m | warning |
| SLO | TelemetryIngestionStopped | zero accepted events over 5m while backend is up | 10m | warning |
| SLO | TelemetryRejectedRateHigh | rejected + duplicate events > 5% of total over 5m | 10m | warning |
| SLO | MqttMessageProcessingErrors | parse/processing errors > 0.1/s over 5m | 10m | warning |
| SLO | MqttConnectionDown | movingtrees_mqtt_connected == 0 | 2m | critical |
| Availability | BackendDown | up{job="backend"} == 0 | 1m | critical |
| Availability | PostgresDown | up{job="postgres"} == 0 | 1m | critical |
| Availability | NginxDown | up{job="nginx"} == 0 | 1m | critical |
| Availability | MosquittoDown | exporter down or mosquitto_up == 0 | 2m | critical |
| Availability | SimulatorDown | up{job="simulator"} == 0 | 5m | warning |
| Capacity | HikariConnectionPoolPending | pending connections > 0 | 5m | warning |
| Capacity | HikariConnectionPoolSaturated | active/max connections > 90% | 5m | warning |
| Capacity | JvmHeapUsageHigh | heap used/max > 90% | 10m | warning |

Each firing alert is sent to Alertmanager at alertmanager:9093. The
Alertmanager configuration groups by alertname and severity, waits 10
seconds before the first notification, repeats grouped notifications every 1
minute while changing, repeats unresolved alerts every 4 hours, resolves after
5 minutes and sends resolved notifications (send_resolved: true) to
http://alert-receiver:5001/alerts.

### Grafana dashboards

Grafana uses a provisioned, non-editable Prometheus datasource pointing to
http://prometheus:9090 and loads dashboards from the mounted dashboards
directory every 30 seconds:

- movingtrees-slo.json (uid: movingtrees-slo, default home): API request
  rate, 5m/1h error ratio, error budget, auth/read/write latency quantiles,
  telemetry delay and event outcomes, domain events and active/firing alerts.
- movingtrees-backend.json: backend availability, process/JVM metrics,
  HikariCP pool utilization, HTTP rate and latency by route, domain event
  rates.
- movingtrees-telemetry.json: MQTT connectivity and adapter results,
  accepted telemetry and reception delay, telemetry outcomes by type, Mosquitto
  broker statistics and simulator publishing/validation metrics.
- movingtrees-infrastructure.json: scrape-target availability, PostgreSQL
  connections/transactions/size/cache/locks/deadlocks, NGINX requests and
  connections.

## How it works

1. **Instrumentation:** the backend exposes Micrometer metrics through
   Actuator; the simulator exposes its own Prometheus text endpoint; exporters
   translate PostgreSQL, NGINX and Mosquitto state into Prometheus metrics.
2. **Scraping:** Prometheus polls every job every 15 seconds over the Compose
   network and stores samples in its TSDB volume.
3. **Rule evaluation:** every 15 seconds Prometheus computes the SLO recording
   rules and evaluates the alert rules over the configured windows.
4. **Alert delivery:** firing rules enter Alertmanager, which deduplicates and
   groups notifications and sends webhook payloads to the local alert receiver.
5. **Visualization:** Grafana queries Prometheus using the provisioned
   datasource and renders the four MovingTrees dashboards.

The alert receiver stores POSTed payloads in memory and prints them to its
container logs; GET /alerts returns the JSON array of payloads received since
the container started. It is a development sink, not durable alert storage.

## When to use it

Use the observability stack when you need runtime visibility:

- during local application development or manual full-stack testing;
- while exercising the system with k6 or manual traffic to inspect errors,
  latency, telemetry delay and resource saturation;
- when investigating a flaky telemetry/MQTT flow or checking whether rejected
  events or simulator validation failures are occurring;
- when validating that the SLO alert rules and dashboards still reflect the
  values committed in docs/slo.md;
- when preparing a demonstration of operational monitoring.

It is not required for normal docker compose up, unit tests, frontend tests
or the isolated full-stack E2E script. The k6 load test remains the hard SLO
gate; Prometheus provides runtime monitoring and is not a substitute for the
k6 assertions. Alert windows and for delays mean alerts intentionally wait
before firing, so a brief spike shorter than the configured for period will
not page.

## How to run and operate

### Start and stop

From the repository root, create .env from .env.example and replace the
placeholder credentials, then start the normal stack plus monitoring:

```sh
bash scripts/run-observability.sh
```

The script runs docker compose -f compose.yaml -f observability/compose.observability.yaml up -d --build
and prints the local endpoint URLs. Extra arguments are passed to up, for
example bash scripts/run-observability.sh --force-recreate.

Stop the stack using the same Compose files:

```sh
docker compose -f compose.yaml -f observability/compose.observability.yaml down
```

Add -v only when you intentionally want to delete the database and
monitoring volumes. Without -v, the named monitoring volumes preserve
Prometheus, Alertmanager and Grafana state.

### Port and credential overrides

| Variable | Default | Effect |
| --- | --- | --- |
| PROMETHEUS_PORT | 9090 | Host port for Prometheus |
| ALERTMANAGER_PORT | 9093 | Host port for Alertmanager |
| GRAFANA_PORT | 3001 | Host port for Grafana |
| ALERT_RECEIVER_PORT | 5001 | Host port for the alert sink |
| GRAFANA_ADMIN_USER | admin | Initial Grafana admin user |
| GRAFANA_ADMIN_PASSWORD | movingtrees | Initial Grafana admin password |
| METRICS_PORT | set to 9102 by overlay | Simulator metrics port; 0 disables it in the base stack |

MQTT_VIEWER_PASSWORD, MQTT_SIMULATOR_PASSWORD and SIMULATOR_API_KEY are
required by the base .env; the Mosquitto exporter uses
MQTT_VIEWER_PASSWORD through the viewer account.

### Inspecting and testing

Useful local checks:

```sh
# Backend actuator metrics and health
curl -s http://localhost:8081/actuator/prometheus | head
curl -s http://localhost:8081/actuator/health

# Prometheus targets, active alerts and configured rules
curl -s http://localhost:9090/api/v1/targets
curl -s http://localhost:9090/api/v1/alerts
curl -s http://localhost:9090/api/v1/rules

# Local Alertmanager webhook sink
curl -s http://localhost:5001/alerts

# Validate configuration after editing rules/configuration
docker run --rm --entrypoint promtool \
  -v "$PWD/observability/prometheus:/etc/prometheus:ro" \
  prom/prometheus:v3.5.0 check config /etc/prometheus/prometheus.yml
docker run --rm --entrypoint promtool \
  -v "$PWD/observability/prometheus:/etc/prometheus:ro" \
  prom/prometheus:v3.5.0 check rules \
  /etc/prometheus/rules/slo-recording.yml \
  /etc/prometheus/rules/alerts.yml
docker run --rm --entrypoint amtool \
  -v "$PWD/observability/alertmanager/alertmanager.yml:/etc/alertmanager/alertmanager.yml:ro" \
  prom/alertmanager:v0.28.1 check-config /etc/alertmanager/alertmanager.yml
SIMULATOR_API_KEY=x MQTT_SIMULATOR_PASSWORD=x MQTT_VIEWER_PASSWORD=x \
  docker compose -f compose.yaml -f observability/compose.observability.yaml config
```

### Changing metrics, alerts or dashboards

- Keep alert thresholds aligned with the **Real** column in docs/slo.md and
  with performance/k6/config.js. Update SloInfoContributor, the recording
  or alert rules, dashboards and docs/slo.md together when a baseline changes.
- Add new backend metrics through Micrometer with bounded label values; use
  timers/histograms for latency and counters for outcomes.
- Keep the Mosquitto exporter topic mapping in
  observability/mosquitto-exporter/mosquitto_exporter.py and simulator
  metric names in simulator/metrics.py consistent with the dashboards and
  alert expressions.
- After editing Grafana JSON, verify that it parses as JSON and keep the
  dashboard UIDs referenced by alert annotations (movingtrees-slo) stable.
- Run the relevant backend, simulator and NGINX checks when changing the
  instrumentation, exporter or proxy configuration.

## Limitations and security

- This stack is intended for local development and demonstration. Prometheus,
  Alertmanager, Grafana, the alert receiver and exporters should not be exposed
  publicly without authentication, TLS and network controls.
- Prometheus and Alertmanager have no authentication in the overlay; Grafana
  has local default credentials and sign-up disabled. Change credentials
  outside local development.
- /actuator/prometheus is scraped on the Compose network. Keep actuator
  endpoints private in deployed environments.
- The alert receiver is an in-memory webhook sink with no persistence or
  retries beyond Alertmanager's behavior; replace the receiver in
  alertmanager.yml to integrate a real notification channel.
- The overlay does not add long-term storage, high availability, remote write
  or a production retention policy; Prometheus storage is local to
  prometheus_data.
- The monitoring overlay does not start or enable MQTT telemetry ingestion for
  the backend by itself; existing Compose environment configuration still
  controls telemetry.mqtt.enabled.