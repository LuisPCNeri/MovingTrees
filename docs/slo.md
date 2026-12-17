# Service Level Objectives (SLOs)

This document defines the performance SLOs for the MovingTrees critical field
worker flow and how the k6 load test enforces them. The enforced thresholds live
in performance/k6/config.js.

The measured path is always through the frontend NGINX proxy (/api/... on the
frontend service), never directly against the backend port.

## Critical flow

One k6 iteration performs login (once per VU session) and then alternates
between two complete flows on vehicles reserved exclusively for that VU:

1. **Discovery and reservation lifecycle** (reservation_cancel)
  - GET /api/hubs
  - GET /api/hubs/{hubId}/vehicles?minLoad=30&minAutonomy=20
  - POST /api/recommendations with {hubId, loadKg: 30, distanceKm: 20}
  - POST /api/reservations/immediate with {vehicleId, durationMinutes: 15}
  - POST /api/reservations/{id}/cancel
2. **Trip lifecycle** (trip_lifecycle)
  - GET /api/hubs
  - GET /api/hubs/{hubId}/vehicles?minLoad=30&minAutonomy=20
  - POST /api/recommendations with {hubId, loadKg: 30, distanceKm: 20}
  - POST /api/reservations/immediate with {vehicleId, durationMinutes: 15}
  - POST /api/trips with {reservationId}
  - POST /api/trips/{id}/end with {hubId}

Each VU gets two dedicated vehicles from the seeded performance fleet. This
avoids artificial 409 conflicts while still exercising reservation and trip
transactions under concurrency. A flow only counts as successful when every
step returns its expected status and the final state (CANCELLED, or PAST
with an endedAt) is correct.

Telemetry reception delay is monitored by the application dashboard, its
configured alert threshold (60 seconds by default), and the Prometheus/
Grafana alert TelemetryReceptionDelayHigh; it is not an HTTP k6 threshold in
this flow because the simulator is stopped before the load phase.

## SLO values

Four profiles are available:

- **Preview**: shorter calibration/smoke profile used while validating the
  harness or a local environment. It is selected with PERF_PROFILE=preview.
- **Real**: the enforced SLO profile and the default for the manual full run.
  It is selected automatically by scripts/run-performance.sh (or explicitly
  with PERF_PROFILE=real).
- **Stress**: ramps the arrival rate from 10 to 40 iterations/s over four
  2-minute stages to exercise the service above the real baseline.
- **Soak**: sustains the real baseline of 10 iterations/s for 30 minutes.

| SLO | Metric / k6 selector | Preview | Real |
| --- | --- | --- | --- |
| Sustained throughput | iterations rate | >= 4.5 iter/s for 20 s (target 5 iter/s) | >= 9.5 iter/s for 2 min (target 10 iter/s) |
| Flow success | flow_success rate | > 98% | > 99% |
| HTTP failures | http_req_failed rate | < 2% | < 1% |
| Checks | checks rate | > 98% | > 99% |
| Authentication latency | http_req_duration{endpoint:auth} | p95 < 2000 ms | p95 < 1500 ms |
| Read latency | http_req_duration{endpoint:read} (/hubs, browse, recommendations) | p95 < 750 ms | p95 < 300 ms; p99 < 800 ms |
| Write latency | http_req_duration{endpoint:write} (reservations, cancel, trips) | p95 < 1200 ms | p95 < 600 ms; p99 < 1500 ms |
| Reservation + cancel flow | flow_duration{flow:reservation_cancel} | p95 < 2000 ms | p95 < 1200 ms; p99 < 2500 ms |
| Trip lifecycle flow | flow_duration{flow:trip_lifecycle} | p95 < 2500 ms | p95 < 1600 ms; p99 < 3000 ms |

The **Real** column is the current SLO baseline for this repository. Any change
to those values must update both this table and performance/k6/config.js.
Thresholds are hard gates: a failed threshold makes k6 exit non-zero and the
wrapper propagate that failure.

## Operational observability

The committed SLO values and the same critical-flow endpoint classes are
instrumented for runtime monitoring through Spring Boot Actuator, Prometheus,
Alertmanager and Grafana. The local monitoring stack lives in observability/
and is an optional Compose overlay, so the normal application stack is
unchanged.

### Actuator and application metrics

The backend includes spring-boot-starter-actuator and the Micrometer
Prometheus registry. The exposed endpoints are:

- GET /actuator/health (liveness/readiness probes and the MQTT connection health indicator)
- GET /actuator/info (configured SLO thresholds under the slo detail)
- GET /actuator/prometheus (Prometheus exposition format)

/actuator/prometheus is scraped from inside the Compose network only. The
backend port is still published for local development; do not expose actuator
endpoints publicly in a deployment.

Custom application metrics complement the default Spring Boot metrics (JVM,
HTTP server, HikariCP, Logback, process):

| Metric | Labels | Purpose |
| --- | --- | --- |
| movingtrees_api_slo_duration_seconds (timer histogram) | endpoint_class, method, route, status, outcome | Server-side latency and request/error SLIs for the critical-flow endpoint classes |
| movingtrees_telemetry_events_total | event_type, result (accepted, duplicate, unknown_vehicle, municipality_mismatch) | Telemetry ingestion volume and rejection reasons |
| movingtrees_telemetry_reception_delay_seconds (timer histogram) | event_type, municipality | Delay between the event timestamp and backend reception |
| movingtrees_mqtt_messages_total | result (processed, parse_failed, processing_error, connect_failure) | MQTT adapter activity and failures |
| movingtrees_mqtt_connected | — | Whether the backend adapter is connected to Mosquitto |
| movingtrees_domain_events_total | domain, action, plus operation-specific labels | Reservations, trips, maintenance tickets, payments, occupancy checks and faults |

The endpoint_class label follows the k6 critical-flow selectors:

- auth: POST /auth/login
- read: GET /hubs, GET /hubs/{hubId}/vehicles, POST /recommendations
- write: POST /reservations/immediate, POST /reservations/{id}/cancel,
  POST /trips, POST /trips/{id}/end
- other: every other API route (still included in the global error rate)

Flow-level k6 metrics (flow_success, flow_duration{flow:reservation_cancel},
flow_duration{flow:trip_lifecycle} and iterations) are measured client-side
across several requests and remain enforced by the k6 load test. Prometheus
monitors the corresponding request-level latency/error SLIs, throughput and
telemetry delay in production-like runs.

### Prometheus, Alertmanager and Grafana

The overlay in observability/compose.observability.yaml adds:

- Prometheus (http://localhost:9090) scraping Prometheus itself, the backend
  actuator endpoint, PostgreSQL/TimescaleDB (postgres-exporter), NGINX
  (nginx-prometheus-exporter), Mosquitto ($SYS metrics exported by
  observability/mosquitto-exporter) and the simulator metrics endpoint.
- Alertmanager (http://localhost:9093) with a local webhook receiver
  (http://localhost:5001/alerts). Replace that receiver in
  observability/alertmanager/alertmanager.yml to send alerts to a real
  notification channel.
- Grafana (http://localhost:3001, default local login admin /
  movingtrees) with provisioned datasource and dashboards:
- movingtrees-slo — SLO overview, latency/error ratios, telemetry delay and active alerts;
- movingtrees-backend — Actuator, JVM, HTTP, HikariCP and domain events;
- movingtrees-telemetry — telemetry ingestion, MQTT broker and simulator;
- movingtrees-infrastructure — availability, PostgreSQL/TimescaleDB and NGINX.

Prometheus recording rules live in
observability/prometheus/rules/slo-recording.yml; alert rules live in
observability/prometheus/rules/alerts.yml. The alert thresholds mirror the
**Real** SLO column:

| Alert | Condition | Window | Severity |
| --- | --- | --- | --- |
| ApiErrorRateHigh | 5xx ratio > 1% with traffic | 5m | critical |
| ApiErrorBudgetBurnSlow | 5xx ratio > 1% with traffic | 1h, for 10m | warning |
| AuthLatencyP95High | auth p95 > 1.5s | 5m | warning |
| ReadLatencyP95High / ReadLatencyP99High | read p95 > 300ms / p99 > 800ms | 5m | warning |
| WriteLatencyP95High / WriteLatencyP99High | write p95 > 600ms / p99 > 1.5s | 5m | warning |
| TelemetryReceptionDelayHigh | average delay > 60s | 5m | warning |
| TelemetryIngestionStopped | zero accepted events while backend is up | 5m, for 10m | warning |
| TelemetryRejectedRateHigh | rejected/duplicate events > 5% | 5m, for 10m | warning |
| MqttMessageProcessingErrors | malformed/failed messages > 0.1/s | 5m, for 10m | warning |
| MqttConnectionDown | backend disconnected from broker | 2m | critical |
| BackendDown, PostgresDown, NginxDown, MosquittoDown | scrape target or broker down | 1–2m | critical |
| SimulatorDown | simulator metrics unavailable | 5m | warning |
| HikariConnectionPoolPending / HikariConnectionPoolSaturated | pending connections > 0 or pool > 90% | 5m | warning |
| JvmHeapUsageHigh | heap usage > 90% | 10m | warning |

### Running observability locally

From the repository root, after creating .env from .env.example:

bash scripts/run-observability.sh

The script starts the normal Compose stack plus Prometheus, Alertmanager,
Grafana, the alert sink and the exporters. Host ports can be overridden with
PROMETHEUS_PORT, ALERTMANAGER_PORT, GRAFANA_PORT and
ALERT_RECEIVER_PORT; Grafana credentials use GRAFANA_ADMIN_USER and
GRAFANA_ADMIN_PASSWORD (local development defaults only). The simulator
exposes its Prometheus endpoint on internal port 9102 when METRICS_PORT=9102
is set by the overlay. The NGINX exporter reads the internal nginx_status
endpoint on port 8081; the viewer MQTT account can read $SYS/# in addition
to telemetry/# so the Mosquitto exporter can publish broker metrics.

## Load profile

| Profile | Executor | Rate | Duration | Pre-allocated VUs | Max VUs |
| --- | --- | --- | --- | --- | --- |
| Preview | constant-arrival-rate | 5 iter/s | 20 s | 10 | 20 |
| Real | constant-arrival-rate | 10 iter/s | 2 min | 20 | 40 |
| Stress | ramping-arrival-rate | 10 → 10 → 20 → 30 → 40 iter/s targets | 8 min (four 2-minute stages) | 20 | 50 |
| Soak | constant-arrival-rate | 10 iter/s | 30 min | 20 | 40 |

The stress profile applies the real-profile error, check, flow-success, and
latency thresholds, and requires zero dropped iterations. It intentionally
does not enforce a fixed iteration-rate threshold because its target rate
changes by stage. The soak profile enforces the real-profile thresholds,
including sustained throughput.

The fixture seeds 50 active field workers and 100 available vehicles, so both
profiles fit the exclusive-vehicle partitioning. Setup fails fast if the hub,
workers, or vehicles are missing.

## Environment and data

- Isolated Compose project movingtrees-perf on ports 13000 (NGINX
  frontend), 18081 (backend, not measured), 15433 (PostgreSQL/TimescaleDB),
  and 11883 (Mosquitto).
- performance/seed/seed.sql creates the performance-municipality,
  performance-team, performance-hub, a vehicle type, 100 vehicles, 50
  workers, the initial municipal rule version, and the team payment account.
- performance/publish_batteries.py publishes one MQTT battery event per
  seeded vehicle at 95%. The wrapper waits until the backend has processed those
  readings before starting k6.
- The simulator service is not started for the load phase, so telemetry noise
  and random faults do not affect measurements.
- The k6 service uses grafana/k6:2.0.0. Summary exports are written under
  performance/results/.

## Running

From the repository root:

PERF_PROFILE=preview bash scripts/run-performance.sh
bash scripts/run-performance.sh   # real profile (default)
PERF_PROFILE=stress bash scripts/run-performance.sh
PERF_PROFILE=soak bash scripts/run-performance.sh

Useful overrides: PERF_KEEP=1 keeps the stack running for inspection and
PERF_COMPOSE_PROJECT changes the isolated Compose project name. The wrapper
always resets its own volume before a run. Run profiles sequentially; each
invocation rebuilds the isolated fixture and writes a timestamped k6 summary
under performance/results/.

The complete load test is manual in GitHub Actions via
.github/workflows/performance.yml (workflow_dispatch), with a profile
input (real or preview). It uploads the k6 summary as an artifact and is not
triggered on pull requests.

## Calibration record

The preview thresholds are the initial calibration values for developing and
debugging the harness. The real thresholds above are the enforced baseline and
are also applied to stress and soak runs (with the stress-specific dropped
iteration gate described above). Compare each k6 summary with the thresholds
and investigate regressions in the backend, database, or fixture before
changing any threshold.

Measured locally on 2026-12-15 with the isolated Compose project, both flows
alternating across the seeded fleet, and the simulator stopped during load:

| Measurement | Preview (20 s, 5 iter/s) | Real (2 min, 10 iter/s) |
| --- | --- | --- |
| Completed iterations | 100 (4.93 iter/s) | 1201 (9.98 iter/s) |
| Flow success | 100% (100/100) | 100% (1201/1201) |
| Checks | 100% (960/960) | 100% (11429/11429) |
| HTTP failures | 0% (0/563) | 0% (0/6628) |
| Auth p95 | 80.27 ms | 131.79 ms |
| Read p95 / p99 | 25.42 ms / 37.23 ms | 18.69 ms / 35.23 ms |
| Write p95 / p99 | 58.48 ms / 81.44 ms | 41.43 ms / 82.13 ms |
| Reservation + cancel flow p95 / p99 | 197.55 ms / 256.73 ms | 137 ms / 320 ms |
| Trip lifecycle flow p95 / p99 | 190.04 ms / 221.45 ms | 170.44 ms / 300.02 ms |

The corresponding summary exports are preview-20261215T175922Z.json and
real-20261215T180019Z.json under performance/results/ (ignored by Git). Both
profiles passed every threshold; no threshold changes were needed after
calibration.
