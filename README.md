# MovingTrees - TQS Group Assignment

[![CI](https://github.com/LuisPCNeri/MovingTrees/actions/workflows/ci.yml/badge.svg?branch=dev)](https://github.com/LuisPCNeri/MovingTrees/actions/workflows/ci.yml?query=branch%3Adev)
[![Quality Gate Status](https://sonarcloud.io/api/project_badges/measure?project=LuisPCNeri_MovingTrees&metric=alert_status)](https://sonarcloud.io/summary/new_code?id=LuisPCNeri_MovingTrees)
[![JaCoCo Coverage](https://raw.githubusercontent.com/LuisPCNeri/MovingTrees/refs/heads/badges/jacoco.svg)](https://github.com/LuisPCNeri/MovingTrees/actions/workflows/ci.yml)

## Project's abstract

MovingTrees is a fleet-as-a-service platform that helps municipalities maintain urban green spaces with electric bicycles, cargo bikes and utility tricycles. Vehicles are distributed across hubs near parks and gardens, where municipal workers can find a suitable vehicle, check its battery and capacity, reserve it and manage their trips. Operators manage the fleet, the hubs and maintenance, while a telemetry simulator generates battery, GPS, lock and fault data to keep vehicle status up to date. The municipality gets a clear view of fleet usage, availability and operational performance.

## Team
| Role | Name | NMEC |
|---|---|---|
| **Team Manager** | Inês Batista | 124877 |
| **Product Owner** | Maria Quinteiro | 124996 |
| **QA** | Luís Néri Correia | 125264 |
| **DevOps Master** | Marcos Costa | 125882 |

## Hot Links
- Jira: https://treelens-pei.atlassian.net/jira/software/projects/MT/boards/35/backlog
- Figma: https://www.figma.com/design/gyrUJyVzN1sllOrNRCTQBR/Sem-t%C3%ADtulo?node-id=0-1&p=f&t=7QF2LMSXCVzl2o97-0
- API Documentation (OpenAPI/Swagger) while running the Spring-Boot Project from the backend directory: http://localhost:8080/swagger-ui/index.html

## Run with Docker Compose

Copy `.env.example` to `.env`, replace the placeholder credentials, then start
the frontend, backend, PostgreSQL, telemetry simulator, and Mosquitto:

```sh
docker compose up --build
```

The frontend is available at <http://localhost:3000>, the backend at
<http://localhost:8081>, PostgreSQL at `localhost:5433`, and MQTT at
`localhost:1883`. Compose uses development-only database credentials by
default; override them with `POSTGRES_DB`, `POSTGRES_USER`, and
`POSTGRES_PASSWORD`. MQTT passwords and `SIMULATOR_API_KEY` are required in
`.env`. Host ports can be changed with `FRONTEND_PORT`, `BACKEND_PORT`,
`POSTGRES_PORT`, and `MQTT_PORT` if the defaults are occupied. Never commit
`.env`.

## Full-stack E2E tests

The root e2e/ suite drives the production NGINX frontend, Spring Boot backend,
PostgreSQL, Mosquitto, and telemetry simulator through an isolated Compose
project. It seeds its own E2E municipality, hubs, vehicles, and users, and
removes its volumes when it finishes.

Install the browser once:
```
cd e2e
npm ci --ignore-scripts
npm run test:e2e:install
cd ..
```

Then run the full suite from the repository root (Docker is required):

bash scripts/run-e2e-fullstack.sh

The script uses movingtrees-e2e and test-only ports and credentials, so it
does not need .env or touch the local development stack. Use E2E_KEEP=1 to
keep the stack running after a run. Pass a spec path to run a subset, for
example bash scripts/run-e2e-fullstack.sh tests/telemetry.e2e.ts. Reports are
written under e2e/reports/. The frontend/e2e/ suite remains the faster
browser suite with mocked API responses.

## Observability

The optional observability overlay adds Prometheus, Alertmanager and Grafana
with dashboards and alerts for the SLOs in [docs/slo.md](docs/slo.md). It
scrapes the backend Actuator endpoint, PostgreSQL/TimescaleDB, NGINX,
Mosquitto and the simulator. See
[observability/observability.md](observability/observability.md) for the
detailed guide covering why the stack exists, its components, metrics, alert
rules, dashboards, usage, limitations and maintenance workflow. After creating
`.env`, start the application and monitoring stack with:

```sh
bash scripts/run-observability.sh
```

Grafana is available at <http://localhost:3001>, Prometheus at
<http://localhost:9090>, and Alertmanager at <http://localhost:9093>. Use
`PROMETHEUS_PORT`, `ALERTMANAGER_PORT`, `GRAFANA_PORT` and
`ALERT_RECEIVER_PORT` to override the local ports. See
[observability/observability.md](observability/observability.md) for the full
operating and validation reference, and
[docs/slo.md](docs/slo.md#operational-observability) for the SLO metric names,
alert thresholds and dashboard summary.

## Performance SLOs

The k6 critical-flow load test and its SLO table are documented in
[docs/slo.md](docs/slo.md). Run it through the NGINX proxy with:

```sh
PERF_PROFILE=preview bash scripts/run-performance.sh
bash scripts/run-performance.sh   # real profile (default)
```

The full run is also available manually from the Performance GitHub Actions
workflow.

## Frontend proxy and security headers

The production frontend's NGINX serves the SPA and proxies `/api/` requests to
the backend, removing the `/api` prefix (for example, `/api/auth/me` is sent to
`/auth/me`). It forwards both session cookies and `Authorization` headers; user
authentication currently uses the `JSESSIONID` session cookie, not bearer
tokens.

NGINX adds `Strict-Transport-Security` (`max-age=31536000`),
`X-Content-Type-Options: nosniff`, and `X-Frame-Options: DENY` to UI and proxied
API responses. Browsers only enforce HSTS over HTTPS, so deploy behind TLS;
local HTTP Compose runs expose the header but do not activate browser HSTS.

Run the Compose proxy checks with:

```sh
bash scripts/test-nginx-config.sh
```

The test verifies API path rewriting, `Authorization` forwarding, security
headers on UI and API responses, unauthenticated API behavior, and SSE proxying.
