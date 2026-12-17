# MovingTrees – Fleet-as-a-Service Platform (TQS Group Assignment)

[![CI](https://github.com/LuisPCNeri/MovingTrees/actions/workflows/ci.yml/badge.svg?branch=dev)](https://github.com/LuisPCNeri/MovingTrees/actions/workflows/ci.yml?query=branch%3Adev)
[![Quality Gate Status](https://sonarcloud.io/api/project_badges/measure?project=LuisPCNeri_MovingTrees&metric=alert_status)](https://sonarcloud.io/summary/new_code?id=LuisPCNeri_MovingTrees)
[![JaCoCo Coverage](https://raw.githubusercontent.com/LuisPCNeri/MovingTrees/refs/heads/badges/jacoco.svg)](https://github.com/LuisPCNeri/MovingTrees/actions/workflows/ci.yml)

## Project abstract

MovingTrees is a fleet-as-a-service platform that helps municipalities maintain
urban green spaces with electric bicycles, cargo bikes and utility tricycles.
Vehicles are distributed across hubs near parks and gardens, where municipal
workers can find a suitable vehicle, check its battery and capacity, reserve it
and manage their trips. Operators manage the fleet, the hubs and maintenance,
while a telemetry simulator generates battery, GPS, lock and fault data to keep
vehicle status up to date. The municipality gets a clear view of fleet usage,
availability and operational performance.

The system is split into a React frontend served through an NGINX reverse proxy,
a Java 21 / Spring Boot REST API, a TimescaleDB/PostgreSQL database, an MQTT
broker (Mosquitto) and an independent Python telemetry simulator. It includes
authentication and role/municipality scoping, fleet and hub management,
reservations and trips, a test payment adapter, maintenance workflows,
notifications, municipal rules, dashboards, observability and performance SLO
checks. See [docs/architecture-notebook/arch.md](docs/architecture-notebook/arch.md)
for the full planned and current architecture.

## Team

| Role | Name | NMEC |
|---|---|---|
| **Team Manager** | Inês Batista | 124877 |
| **Product Owner** | Maria Quinteiro | 124996 |
| **QA** | Luís Néri Correia | 125264 |
| **DevOps Master** | Marcos Costa | 125882 |

## Hot Links
### Project management, design and external tools
- [Application](http://192.168.160.37:3000/) (only works within the UA network)
- [Jira project board](https://treelens-pei.atlassian.net/jira/software/projects/MT/boards/35/backlog)
- [Figma design/prototype](https://www.figma.com/design/gyrUJyVzN1sllOrNRCTQBR/Sem-t%C3%ADtulo?node-id=0-1&p=f&t=7QF2LMSXCVzl2o97-0)
- [CI workflow runs](https://github.com/LuisPCNeri/MovingTrees/actions/workflows/ci.yml)
- [Performance workflow runs](https://github.com/LuisPCNeri/MovingTrees/actions/workflows/performance.yml)
- [Dependency vulnerability scan workflow runs](https://github.com/LuisPCNeri/MovingTrees/actions/workflows/dependency-vulnerability-scan.yml)
- [Container image scan workflow runs](https://github.com/LuisPCNeri/MovingTrees/actions/workflows/container-image-scan.yml)
- [Xray import workflow runs](https://github.com/LuisPCNeri/MovingTrees/actions/workflows/xray-import.yml)
- [Deploy workflow runs](https://github.com/LuisPCNeri/MovingTrees/actions/workflows/deploy.yml)
- [SonarCloud project dashboard](https://sonarcloud.io/summary/new_code?id=LuisPCNeri_MovingTrees)

### Local application and monitoring endpoints
- [Frontend UI (Docker Compose)](http://localhost:3000) (requires the Docker Compose stack to be running)
- [Backend API root (Docker Compose)](http://localhost:8081) (requires the Docker Compose stack to be running)
- [Backend API root (standalone)](http://localhost:8080) (requires the backend to be running from backend/)
- [Swagger UI (Docker Compose)](http://localhost:8081/swagger-ui/index.html) (requires the Docker Compose stack to be running)
- [Swagger UI (standalone backend)](http://localhost:8080/swagger-ui/index.html) (requires the backend to be running from backend/)
- [Backend health (Docker Compose)](http://localhost:8081/actuator/health) (requires the Docker Compose stack to be running)
- [Backend health (standalone)](http://localhost:8080/actuator/health) (requires the backend to be running from backend/)
- [Backend Actuator info (Docker Compose)](http://localhost:8081/actuator/info) (requires the Docker Compose stack to be running)
- [Backend Prometheus metrics (Docker Compose)](http://localhost:8081/actuator/prometheus) (requires the Docker Compose stack to be running)
- [Frontend development server](http://localhost:5173) (requires npm run dev in frontend/ and a reachable backend)
- [Grafana](http://localhost:3001) (requires the observability stack, started with scripts/run-observability.sh)
- [Prometheus](http://localhost:9090) (requires the observability stack, started with scripts/run-observability.sh)
- [Alertmanager](http://localhost:9093) (requires the observability stack, started with scripts/run-observability.sh)
- [Local alert receiver](http://localhost:5001/alerts) (requires the observability stack, started with scripts/run-observability.sh)
- MQTT broker at localhost:1883 (requires the Docker Compose stack to be running; use MQTT_PORT to override)
- PostgreSQL/TimescaleDB at localhost:5433 (requires the Docker Compose stack to be running; use POSTGRES_PORT to override)

### Documentation hot links
- [API reference](docs/api.md)
- [Architecture notebook](docs/architecture-notebook/arch.md)
- [Software Quality Assurance (SQA) tools](docs/sqa.md)
- [Observability guide](docs/observability.md)
- [Service Level Objectives (SLOs)](docs/slo.md)
- [User stories](docs/checkpoints/I2/user-stories.md)

## Architecture and main flows

- **Backend (backend/)** owns business rules, persistence, session
  authentication, fleet lifecycle, reservations, trips, maintenance, municipal
  rules, payments, alerts and telemetry processing. It is a Spring Boot 4
  application with Flyway migrations (V1–V31), Hibernate schema validation,
  Spring Data JPA, Springdoc OpenAPI, MQTT ingestion and Actuator metrics.
  Controller code stays thin; services and domain types hold business decisions.
  The API contract is documented in [docs/api.md](docs/api.md) and exposed at
  Swagger UI when the backend is running.
- **Frontend (frontend/)** is a React 19 SPA with TypeScript, Vite and
  Tailwind CSS. It uses a path switch in App.tsx and plain anchor navigation,
  with pages grouped by product area. It relies on the JSESSIONID session
  cookie and calls /api/... through NGINX.
- **NGINX (frontend/nginx.conf)** serves the SPA, proxies /api/ to the
  backend while stripping the /api prefix, forwards cookies and
  Authorization, adds security headers, limits request bodies to 6 MB, and
  disables buffering for the SSE endpoint /api/fleet/live/stream.
- **Database (compose.yaml)** uses TimescaleDB 2.18.2 on PostgreSQL 16. The
  telemetry_event table is a hypertable with one-day chunks, a dedupe index and
  a 30-day retention policy. Relational domain tables keep users, teams, fleet,
  hubs, reservations, trips, tickets, alerts, notifications, municipal rules and
  the payment ledger.
- **Telemetry pipeline** is decoupled through MQTT. The simulator fetches the
  fleet registry from GET /internal/simulator/fleet using
  X-Simulator-Api-Key, validates every event against
  schemas/telemetry-event.schema.json, and publishes QoS 1 messages to
  telemetry/<municipality>/<serial>. The backend connects as viewer,
  validates topic/payload consistency, persists accepted events, updates vehicle
  state, reacts to faults and pushes live updates over SSE.
- **Simulator (simulator/)** is an independent Python 3.12 service with
  configurable PUBLISH_RATE, VEHICLE_COUNT, FAULT_PROBABILITY and optional
  Prometheus metrics via METRICS_PORT. It also supports
  python -m simulator --inject-fault VEHICLE_ID FAULT_TYPE SEVERITY. See
  [simulator/README.md](simulator/README.md).
- **Observability (observability/)** is an optional Compose overlay adding
  Prometheus, Alertmanager, Grafana and exporters for the backend Actuator,
  PostgreSQL/TimescaleDB, NGINX, Mosquitto and simulator. See
  [docs/observability.md](docs/observability.md) and
  [docs/slo.md](docs/slo.md).
- **Performance (performance/)** contains the k6 critical-flow load test
  through the NGINX proxy, with preview and real SLO profiles, isolated seed
  data and threshold gates. See [docs/slo.md](docs/slo.md).

The full current architecture, data flows and differences from the initial plan
are in [docs/architecture-notebook/arch.md](docs/architecture-notebook/arch.md).
The HTTP endpoints and error conventions are in [docs/api.md](docs/api.md).

## Getting started

### Prerequisites

- Docker Engine with the Docker Compose plugin for the full stack, isolated E2E,
  NGINX checks, performance tests, observability and Testcontainers-based
  backend integration tests.
- Java 21 (or use the Maven wrapper with a compatible installed JDK) for local
  backend development and tests.
- Node.js 22 or newer for frontend development and tests (CI uses Node 22; the
  frontend Docker image builds with Node 24).
- Python 3.12 for local simulator development and tests.
- Git and curl for the repository scripts.

### Environment configuration

Copy .env.example to .env and replace the placeholder secrets before starting
Compose:

```sh
cp .env.example .env
```

The required secrets are POSTGRES_PASSWORD, MQTT_SIMULATOR_PASSWORD,
MQTT_VIEWER_PASSWORD and SIMULATOR_API_KEY. Never commit .env, generated
passwords, cookies.txt or other local credentials; they are ignored by Git.
Host ports can be overridden with FRONTEND_PORT, BACKEND_PORT,
POSTGRES_PORT and MQTT_PORT.

### Run the whole stack with Docker Compose

```sh
docker compose up --build
```

With default ports the stack exposes:

| Service | Local endpoint |
| --- | --- |
| Frontend + NGINX proxy | <http://localhost:3000> |
| Backend API + Swagger + Actuator | <http://localhost:8081> |
| PostgreSQL/TimescaleDB | localhost:5433 |
| Mosquitto MQTT broker | localhost:1883 |
| Telemetry simulator | runs inside Compose; optionally exposes metrics via METRICS_PORT |

The backend applies Flyway migrations on startup, connects to MQTT and the
simulator discovers the seeded fleet from the backend registry. Stop with
Ctrl+C or docker compose down. Use docker compose down -v only when you
intentionally want to delete the local database and photo volumes.

### Run services individually

#### Backend only

The backend needs PostgreSQL/TimescaleDB and, for telemetry ingestion, Mosquitto.
The quickest way to provide the dependencies is to start only those Compose
services, then run Spring Boot locally:

```sh
cp .env.example .env   # once; replace placeholders
docker compose up -d database broker

cd backend
SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5433/movingtrees \
SPRING_DATASOURCE_USERNAME=movingtrees \
SPRING_DATASOURCE_PASSWORD=replace-me \
SIMULATOR_API_KEY=replace-me \
./mvnw spring-boot:run
```

The backend listens on http://localhost:8080. To enable MQTT telemetry
ingestion while running standalone, also set TELEMETRY_MQTT_ENABLED=true,
TELEMETRY_MQTT_HOST=localhost, TELEMETRY_MQTT_PORT=1883,
TELEMETRY_MQTT_USERNAME=viewer and TELEMETRY_MQTT_PASSWORD to the value used
for MQTT_VIEWER_PASSWORD.

#### Frontend only

```sh
cd frontend
npm ci
npm run dev
```

The Vite dev server runs at <http://localhost:5173> and proxies /api to
http://localhost:8080 by default. If the backend is the Compose service on
port 8081, run API_URL=http://localhost:8081 npm run dev. See
[frontend/README.md](frontend/README.md).

#### Simulator only

Install the pinned requirements from simulator/ and run the module from the
repository root after exporting the required environment variables:

```sh
python3 -m venv .venv
source .venv/bin/activate          # Windows: .venv\Scripts\activate
python -m pip install -r simulator/requirements.txt -r simulator/requirements-dev.txt

export PUBLISH_RATE=1
export VEHICLE_COUNT=10
export FAULT_PROBABILITY=0.01
export SIMULATOR_REGISTRY_URL=http://localhost:8080/internal/simulator/fleet
export SIMULATOR_API_KEY=replace-me
export MQTT_HOST=localhost
export MQTT_PORT=1883
export MQTT_USERNAME=simulator
export MQTT_PASSWORD=replace-me
python -m simulator
```

The registry must contain at least VEHICLE_COUNT valid vehicles with hubs and
unique serials; the simulator validates the registry and every payload against
schemas/telemetry-event.schema.json. Environment parsing and validation live
in simulator/config.py. See [simulator/README.md](simulator/README.md) for the
configuration table and generator behavior.

## Quality and testing

MovingTrees follows a layered quality strategy: fast unit and component tests
close to the code, real-dependency integration tests with Testcontainers,
Gherkin/Cucumber acceptance tests, mocked browser tests, real full-stack
browser tests, contract checks, static analysis, coverage gates, security
scanning, performance SLO gates and requirements traceability. The full tool
inventory and rationale are in [docs/sqa.md](docs/sqa.md).

### Test layers at a glance

| Area | Test type | Location / tooling | Needs Docker? |
| --- | --- | --- | --- |
| Backend | Unit tests | JUnit 5, Mockito, AssertJ in backend/src/test/java/**/*Test.java via Maven Surefire | No |
| Backend | Integration tests | *IT.java with Spring Boot Test, MockMvc/random port, Testcontainers (TimescaleDB and Mosquitto), Awaitility via Maven Failsafe | Yes |
| Backend | Acceptance tests | Cucumber 7 + JUnit Platform Suite, feature files in backend/src/test/resources/features/ | Yes (runs under verify) |
| Backend | Coverage gate | JaCoCo XML/HTML report and 70% line coverage check in verify | Same as verify |
| Frontend | Component/page tests | Vitest + Testing Library + jsdom, frontend/src/**/*.test.tsx, mocked fetch | No |
| Frontend | Browser tests | Playwright in frontend/e2e/*.e2e.ts, Vite dev server on port 5199 with mocked API | No backend; Chromium must be installed |
| Frontend | Static/type/build checks | ESLint, tsc -b through npm run build, V8 LCOV coverage | No |
| Simulator | Unit tests | pytest for generators, config, registry, publisher, metrics in simulator/tests/ | No |
| Simulator | MQTT integration tests | simulator/tests/test_mqtt_integration.py starts a temporary Mosquitto Compose service | Yes |
| Simulator | Contract validation | jsonschema Draft 2020-12 validation against schemas/telemetry-event.schema.json | No |
| Full-stack E2E | Real browser flows | Root e2e/ Playwright suite against real NGINX, backend, DB, broker and simulator | Yes |
| Proxy checks | NGINX configuration checks | scripts/test-nginx-config.sh with isolated Compose fixture | Yes |
| Performance | k6 SLO checks | performance/k6/ through NGINX, preview and real profiles | Yes |
| Observability | Runtime monitoring and alerts | Prometheus, Alertmanager, Grafana and exporters via optional overlay | Yes |
| Cross-cutting | Static analysis and quality gate | SonarCloud via sonar-project.properties and CI sonar job | No local Docker; requires SONAR_TOKEN in CI |
| Cross-cutting | Dependency vulnerability scan | OSV-Scanner workflow and weekly Dependabot updates | No |
| Cross-cutting | Container image scan | Trivy scans the built backend, frontend and simulator images in CI | Yes |
| Cross-cutting | Requirements traceability | Xray annotations/markers and xray-import.yml | No |

### Run backend tests

```sh
cd backend
./mvnw test       # unit tests only (Maven Surefire)
./mvnw verify     # package, unit tests, integration tests, acceptance tests and JaCoCo gate
```

./mvnw verify runs *IT tests through Maven Failsafe and enforces the
configured 70% JaCoCo line coverage minimum. Integration tests start disposable
TimescaleDB and Mosquitto containers with Testcontainers, so Docker must be
available. Acceptance tests execute the Cucumber feature files under
backend/src/test/resources/features/, including user stories, alternative
flows, the telemetry adapter contract and the payment adapter contract. Reports
are written under backend/target/surefire-reports,
backend/target/failsafe-reports, backend/target/xray-reports and
backend/target/site/jacoco/.

### Run frontend tests

```sh
cd frontend
npm ci
npm run lint
npm test
npm run test:e2e:install   # first time only: installs Chromium
npm run test:e2e
npm run build
```

- npm test runs Vitest component and page tests with jsdom, Testing Library
  and the shared mockApi helper in frontend/src/test/. Tests opt into jsdom
  with // @vitest-environment jsdom where needed.
- npm run test:e2e runs Playwright with API requests intercepted with
  page.route; no backend is required. The Vite server runs on port 5199.
  Playwright writes frontend/reports/playwright-xray.xml.
- npm run build performs the TypeScript project check (tsc -b) and produces
  the production bundle.
- npm run lint runs ESLint with React Hooks and React Refresh rules.
- CI can enable coverage with npm test -- --coverage.enabled, producing
  frontend/coverage/lcov.info for SonarCloud.

### Run simulator tests

From the repository root:

```sh
python3 -m venv .venv
source .venv/bin/activate          # Windows: .venv\Scripts\activate
python -m pip install -r simulator/requirements.txt -r simulator/requirements-dev.txt
python -m pytest simulator
```

Alternatively run from simulator/:

```sh
cd simulator
python -m pytest
```

The MQTT integration test starts a temporary Mosquitto service with Docker
Compose and exercises the real simulator process, authorization rejection,
fault injection, resilience to registry unavailability and configured rate/fleet
size. Without Docker, run the unit subset:

```sh
python -m pytest simulator --ignore=simulator/tests/test_mqtt_integration.py
```

To generate coverage like CI and SonarCloud do:

```sh
python -m pytest -c simulator/pytest.ini --cov=simulator --cov-report=xml
```

Tests use @pytest.mark.requirements("MT-xx"); simulator/tests/conftest.py
converts those markers into JUnit user properties for Xray.

### Run full-stack E2E tests

The root e2e/ suite drives the production NGINX frontend, Spring Boot backend,
PostgreSQL, Mosquitto and telemetry simulator through an isolated Compose project
(movingtrees-e2e). It seeds its own E2E municipality, hubs, vehicles and users
from e2e/seed.sql and removes its volumes when finished.

Install the browser once:

```sh
cd e2e
npm ci --ignore-scripts
npm run test:e2e:install
cd ..
```

Run the full suite from the repository root (Docker required):

```sh
bash scripts/run-e2e-fullstack.sh
```

The script uses test-only ports and credentials (FRONTEND_PORT 13001,
BACKEND_PORT 18082, POSTGRES_PORT 15434, MQTT_PORT 11884) and does not
need the developer .env or touch the local development stack. Useful options:

```sh
bash scripts/run-e2e-fullstack.sh tests/telemetry.e2e.ts
E2E_KEEP=1 bash scripts/run-e2e-fullstack.sh
```

Reports are written under e2e/reports/, with Playwright artifacts under
e2e/test-results/. On failure the script prints recent service logs. See
e2e/playwright.config.ts and e2e/tests/ for the browser flows.

### Run NGINX proxy checks

```sh
bash scripts/test-nginx-config.sh
```

This check starts an isolated Docker Compose fixture and verifies /api path
rewriting, Authorization forwarding, security headers (HSTS,
X-Content-Type-Options, X-Frame-Options), unauthenticated API behavior,
multipart upload limits (201 for valid uploads, 413 JSON error for oversized
requests) and SSE proxying with buffering disabled. See
scripts/nginx-compose-test.yaml, scripts/nginx-test-upstream.py and
frontend/nginx.conf.

### Run performance / SLO tests

The k6 critical-flow suite always measures through the frontend NGINX proxy,
never directly against the backend. Start the isolated performance stack with
the preview profile for a quick check, or the real profile (default) for the
enforced SLO baseline:

```sh
PERF_PROFILE=preview bash scripts/run-performance.sh
bash scripts/run-performance.sh   # real profile
```

The wrapper resets the isolated movingtrees-perf Compose project, seeds 100
vehicles, 50 field workers, a hub, rules and payment account, publishes initial
battery telemetry, runs k6 and stores a summary under performance/results/.
Useful overrides include PERF_KEEP=1 (keep the stack for inspection) and
PERF_COMPOSE_PROJECT. Threshold failures make k6 exit non-zero and fail the
script. The full SLO table (throughput, success rate, HTTP failures, latency and
flow durations) and calibration record are in [docs/slo.md](docs/slo.md). The
same load test can be started manually from the Performance workflow.

### Run the observability stack

After creating .env, start the normal application plus Prometheus,
Alertmanager, Grafana and the exporters:

```sh
bash scripts/run-observability.sh
```

The overlay exposes Grafana at <http://localhost:3001> (local development
default admin / movingtrees), Prometheus at <http://localhost:9090>,
Alertmanager at <http://localhost:9093> and the local alert sink at
<http://localhost:5001/alerts>. Host ports can be overridden with
GRAFANA_PORT, PROMETHEUS_PORT, ALERTMANAGER_PORT and
ALERT_RECEIVER_PORT; Grafana credentials use GRAFANA_ADMIN_USER and
GRAFANA_ADMIN_PASSWORD.

The stack scrapes backend Actuator metrics
(/actuator/health, /actuator/info, /actuator/prometheus), PostgreSQL,
NGINX status, Mosquitto $SYS metrics and simulator metrics. It evaluates SLO
recording and alert rules, routes alerts to the local webhook sink and provides
Grafana dashboards for SLO, backend, telemetry and infrastructure. Detailed
metrics, alert rules, dashboard descriptions, limitations and maintenance steps
are in [docs/observability.md](docs/observability.md); the SLO metric contract is
in [docs/slo.md](docs/slo.md).

### Contract validation

The telemetry contract is shared between components:

- schemas/telemetry-event.schema.json defines the JSON event payload.
- The simulator validates every event before publishing and its tests validate
  generated payloads against the same schema.
- The backend parser (simulator contract counterpart in
  services/telemetry) validates topic shape, schema version, municipality and
  serial consistency, event type, timestamps and event-specific ranges/fault
  severity combinations.
- The API contract is documented in [docs/api.md](docs/api.md); integration and
  Cucumber tests exercise controller, persistence and adapter behavior.

Keep schema, simulator, backend parser, frontend API modules and
docs/api.md compatible in the same change.

### Static analysis, coverage and SonarCloud

sonar-project.properties configures sources from backend/src/main,
frontend/src and simulator, and tests from backend/src/test,
frontend/src, frontend/e2e and simulator/tests, with exclusions for test
files and helpers. SonarCloud ingests:

- JaCoCo XML from backend verify;
- frontend V8 LCOV from npm test -- --coverage.enabled;
- Python coverage XML from pytest --cov=simulator --cov-report=xml.

The sonar job in .github/workflows/ci.yml runs those three suites and waits
for the quality gate (sonar.qualitygate.wait=true). It requires the
SONAR_TOKEN secret and is skipped for Dependabot or fork pull requests. The
current quality gate and coverage badges are linked at the top of this README.

### Requirements traceability with Xray

Tests are linked to Jira user stories (MT-xx) with each area's native
mechanism:

- **Backend:** @Requirement("MT-xx") from xray-junit-extensions; a JUnit
  platform listener writes annotated tests to backend/target/xray-reports/.
- **Frontend unit/component:** { meta: { requirements: ['MT-xx'] } } consumed
  by the custom Vitest reporter in frontend/src/test/xray-reporter.ts.
- **Frontend mocked E2E:** cover(testInfo, 'MT-xx') in frontend/e2e/xray.ts,
  consumed by the Playwright JUnit reporter.
- **Simulator:** @pytest.mark.requirements("MT-xx"), transformed into JUnit
  user properties by simulator/tests/conftest.py.

After CI completes, .github/workflows/xray-import.yml downloads the
*-test-reports artifacts, prunes test cases without a requirements property,
merges them into per-area JUnit files, imports them into the Xray MT project and
organizes story-linked tests into folders with
.github/scripts/xray_story_folders.py. It requires XRAY_CLIENT_ID and
XRAY_CLIENT_SECRET secrets; local runs do not need them. See
[docs/sqa.md](docs/sqa.md) for the complete tool and reporting description.

### Security, dependency and quality checks

- **OSV-Scanner** runs on pushes, pull requests, weekly schedules and manual
  dispatch through the pinned google/osv-scanner-action reusable workflow,
  scans the repository recursively and fails on vulnerabilities.
- **Trivy container image scanning** builds the backend, frontend and simulator
  images and scans their OS packages and application libraries for HIGH and
  CRITICAL vulnerabilities with fixes, failing the workflow on findings. The
  runtime Dockerfile stages apply the available OS security updates at build
  time (apt in the backend and simulator images, apk in the frontend image),
  and the backend JRE uses the eclipse-temurin:21-jre-noble base. The scan runs
  on relevant pushes and pull requests, a weekly schedule and manual dispatch
  through .github/workflows/container-image-scan.yml, and can be run locally
  with bash scripts/scan-container-images.sh. Reports are written to
  reports/trivy/.
- **Dependabot** checks GitHub Actions, Maven (/backend), npm (/frontend)
  and pip (/simulator) weekly on Mondays.
- **Frontend checks** combine ESLint, TypeScript validation and Vitest coverage.
- **Backend checks** combine unit, integration and acceptance tests with
  JaCoCo's 70% line coverage gate.
- **Proxy checks** enforce API rewriting, upload limits, security headers and
  SSE behavior at the NGINX boundary.
- **Secrets hygiene:** .env, cookies.txt and generated broker credentials
  are ignored by Git; use placeholders in .env.example and test-only
  credentials in isolated Compose projects. Do not expose Actuator endpoints
  publicly; they are intended for local development and the Compose network.
- **AI-assisted work:** follow [docs/ai_policy.md](docs/ai_policy.md). The
  contributor remains responsible for correctness, security, licensing, privacy
  and review of any generated content.

### CI/CD workflows and quality gates

| Workflow | Trigger | Purpose |
| --- | --- | --- |
| .github/workflows/ci.yml | Push to dev/main, PRs to dev/main, manual dispatch | Change path detection; runs frontend, backend, simulator, NGINX, full-stack E2E and SonarCloud jobs; uploads reports and artifacts; publishes the JaCoCo badge on pushes to dev/main |
| .github/workflows/performance.yml | Manual workflow_dispatch with profile choice (real/preview) | Runs k6 through NGINX and uploads performance/results/ artifact |
| .github/workflows/xray-import.yml | Completed CI runs matching branch/event rules | Merges story-linked JUnit reports and imports them into Xray |
| .github/workflows/dependency-vulnerability-scan.yml | Push, PR, weekly schedule, manual dispatch | Runs OSV-Scanner and fails on vulnerabilities |
| .github/workflows/container-image-scan.yml | Relevant push/PR paths, weekly schedule, manual dispatch | Builds and scans the backend, frontend and simulator images with Trivy and fails on HIGH/CRITICAL fixable vulnerabilities; uploads reports/trivy/ |
| .github/workflows/deploy.yml | Push to main | Deploys with Docker Compose on a self-hosted runner using repository secrets |

The CI path filter avoids running unrelated jobs when only one area changes,
while changes to .github/workflows/ci.yml or workflow-wide files enable the
applicable jobs. Each project job uploads test reports consumed by the Xray
import workflow. See [docs/sqa.md](docs/sqa.md) for the detailed tool-to-gate
mapping. backend/pom.xml also declares WireMock and Playwright test
dependencies that are currently unused by backend tests, as noted in
[docs/sqa.md](docs/sqa.md).

### Test isolation and reproducibility

- Backend integration tests use Testcontainers to create clean TimescaleDB and
  Mosquitto instances; Flyway applies migrations and Hibernate validates the
  schema, so tests do not depend on the developer database.
- Full-stack E2E uses its own Compose project, ports, credentials, seed data and
  volumes, and removes them afterward unless E2E_KEEP=1 is set.
- Performance tests use a separate Compose project, ports, seed data and initial
  telemetry, with the simulator stopped during the measured load phase.
- Frontend component tests stub API calls through shared helpers; mocked
  Playwright tests intercept requests with page.route, so they run without a
  backend.
- Simulator tests use fixed configuration inputs and a temporary Mosquitto
  container; generators expose deterministic seams and validation tests cover
  invalid configuration/payload edge cases.

## API, telemetry and data contracts

The HTTP API is consumed through NGINX at /api/... with the /api prefix
stripped before reaching the backend. Login uses POST /auth/login and creates a
JSESSIONID session cookie used by browser clients; protected endpoints also
honor the role and municipality scope. The simulator fleet endpoint uses a
shared X-Simulator-Api-Key header instead of a session. The complete endpoint
reference, payloads, status codes and error shape are in
[docs/api.md](docs/api.md); the interactive OpenAPI UI is at Swagger UI when the
backend is running.

Telemetry events are produced by the Python simulator, validated against
schemas/telemetry-event.schema.json and published over MQTT. The backend
parser validates and persists accepted events, maintains latest vehicle state
and live SSE updates, creates automatic maintenance tickets for faults and
recomputes vehicle/hub availability. Keep the schema, simulator parser/publisher
and backend parser changes synchronized.