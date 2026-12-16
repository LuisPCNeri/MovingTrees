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

Telemetry reception delay is monitored by the application dashboard and its
configured alert threshold (60 seconds by default); it is not an HTTP k6
threshold in this flow because the simulator is stopped before the load phase.

## SLO values

Two profiles exist:

- **Preview**: shorter calibration/smoke profile used while validating the
  harness or a local environment. It is selected with PERF_PROFILE=preview.
- **Real**: the enforced SLO profile and the default for the manual full run.
  It is selected automatically by scripts/run-performance.sh (or explicitly
  with PERF_PROFILE=real).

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

## Load profile

| Profile | Executor | Rate | Duration | Pre-allocated VUs | Max VUs |
| --- | --- | --- | --- | --- | --- |
| Preview | constant-arrival-rate | 5 iter/s | 20 s | 10 | 20 |
| Real | constant-arrival-rate | 10 iter/s | 2 min | 20 | 40 |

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

Useful overrides: PERF_KEEP=1 keeps the stack running for inspection and
PERF_COMPOSE_PROJECT changes the isolated Compose project name. The wrapper
always resets its own volume before a run.

The complete load test is manual in GitHub Actions via
.github/workflows/performance.yml (workflow_dispatch), with a profile
input (real or preview). It uploads the k6 summary as an artifact and is not
triggered on pull requests.

## Calibration record

The preview thresholds are the initial calibration values for developing and
debugging the harness. The real thresholds above are the enforced baseline;
after running the real profile, compare the k6 summary with the table and
investigate regressions in the backend, database, or fixture before changing
any threshold.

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