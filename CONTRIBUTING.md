code and let us know so we can update this guide.

## The project at a glance

MovingTrees is split into four main pieces:

- **Backend:** a Java 21 and Spring Boot REST API. It owns the business rules,
  persistence, session-based authentication, fleet lifecycle, reservations,
  alerts, and telemetry processing.
- **Frontend:** a React and TypeScript single-page application. It talks to the
  backend through `/api` and presents separate screens for field workers and
  fleet operators.
- **Simulator:** a Python service that fetches the configured fleet, generates
  battery, GPS, lock, and fault events, validates their shape, and publishes
  them over MQTT.
- **Supporting services:** PostgreSQL with TimescaleDB extensions and a
  Mosquitto MQTT broker, normally started with Docker Compose.

The main data flow looks like this: the browser calls the backend; the backend
reads and updates the database; the simulator reads the fleet registry from the
backend and publishes telemetry to Mosquitto; and the backend can subscribe to
those events to update its live view of vehicles.

## Repository map

```text
.
├── backend/
│   ├── src/main/java/pt/ua/MovingTree/  # Spring Boot application code
│   ├── src/main/resources/              # application settings and Flyway SQL
│   ├── src/test/java/                   # unit and integration tests
│   └── pom.xml                           # Maven dependencies and build
├── frontend/
│   ├── src/api/                         # API calls and shared hooks
│   ├── src/components/                  # reusable UI components
│   ├── src/pages/                       # screens, grouped by product area
│   ├── src/test/                        # shared UI test helpers
│   ├── e2e/                             # mocked Playwright browser tests
│   └── package.json                     # npm scripts and dependencies
├── e2e/
│   ├── tests/                           # full-stack Playwright browser flows
│   ├── seed.sql                         # isolated E2E dataset
│   └── playwright.config.ts             # browser suite configuration
├── simulator/
│   ├── generators/                      # battery, GPS, lock, and fault models
│   ├── tests/                           # Python unit and integration tests
│   ├── config.py                        # environment configuration
│   ├── registry.py                      # backend fleet registry client
│   ├── publisher.py                     # MQTT publisher
│   ├── pytest.ini                       # pytest configuration
│   └── requirements*.txt                # pinned Python dependencies
├── schemas/
│   └── telemetry-event.schema.json      # telemetry message contract
├── mosquitto/                           # broker configuration and ACL
├── observability/                       # Prometheus, Alertmanager and Grafana assets
├── scripts/                             # repository-level helper checks
├── docs/                                # API and project documentation
├── compose.yaml                         # local multi-service environment
└── .github/workflows/                   # GitHub Actions workflows
```

There are also feature and course checkpoint documents under `docs/`. Keep
documentation close to the code it explains when it is specific to one area;
use the root README for setup and high-level project information.

## Getting a local environment running

The easiest way to run the whole application is Docker Compose. You will need
Docker with the Compose plugin and a copy of the example environment file.

```sh
cp .env.example .env
```

Edit `.env` and replace the placeholder values for database, MQTT, and simulator
credentials. Keep this file local: do not commit `.env`, passwords, or generated
broker credentials.

Then start the services:

```sh
docker compose up --build
```

With the default host ports, the frontend is at `http://localhost:3000`, the
backend is at `http://localhost:8081`, PostgreSQL is at `localhost:5433`, and
MQTT is at `localhost:1883`. The Compose file defines TimescaleDB for the
database service and Mosquitto for the broker. The backend applies Flyway
migrations when it starts.

To stop the services, press `Ctrl+C`, or run `docker compose down` in another
terminal. Database data is kept in the named `postgres_data` volume. Use
`docker compose down -v` only when you intentionally want to delete that local
database volume.

The `.env.example` file documents the Compose variables. In particular,
`SIMULATOR_API_KEY`, `MQTT_SIMULATOR_PASSWORD`, and `MQTT_VIEWER_PASSWORD` must
be set to non-placeholder values for the local stack to start. Host ports can
be changed with `FRONTEND_PORT`, `BACKEND_PORT`, `POSTGRES_PORT`, and `MQTT_PORT`.

## Working on the backend

### How the backend is organized

Backend production code lives under
`backend/src/main/java/pt/ua/MovingTree/`:

| Package | Responsibility |
|---|---|
| `config` | Application configuration, including time and password settings. |
| `controllers` | HTTP endpoints and request/response wiring. |
| `domain` | Business concepts and rules that do not belong to persistence or HTTP. |
| `dtos` | Request and response types exposed through the API. |
| `entities` | JPA entities mapped to database tables. |
| `enums` | Shared enumerated states and roles. |
| `exceptions` | Domain and application errors that are mapped to API responses. |
| `repositories` | Spring Data access and database queries. |
| `security` | Caller identity, session context, and access guards. |
| `services` | Use cases and coordination between domain, persistence, and integrations. |
| `services/telemetry` | Telemetry parsing, ingestion, history, and live fleet updates. |

When adding an API feature, follow the existing flow: keep HTTP details in a
controller, validate and apply business rules in a service or domain type, use a
repository for persistence, and expose deliberate DTOs rather than returning
JPA entities directly. Put shared API error mapping in the existing exception
handling instead of repeating it in individual controllers.

Authentication currently uses the `JSESSIONID` session cookie. The browser
development proxy and production NGINX setup preserve that cookie. Do not
assume the API uses bearer-token authentication when changing API calls or
security behavior.

### Backend commands

Use the Maven wrapper from the backend directory:

```sh
cd backend
./mvnw test       # unit and controller-mock tests
./mvnw verify     # full build, unit tests, integration tests, and coverage check
```

On Windows, use `mvnw.cmd` instead. The CI job runs:

```sh
./mvnw --batch-mode --no-transfer-progress verify
```

`verify` is the useful command before opening a backend PR. The Maven
configuration separates unit tests, which run through Surefire, from
integration tests whose class names end in `IT`, which run through Failsafe.
The build also checks that line coverage is at least 70%.

Many integration tests extend `PostgresIntegrationTest`. That base class starts
a TimescaleDB Testcontainers instance and points Spring at it; some telemetry
tests also start Mosquitto containers. Docker must be running for these tests.
The PostgreSQL service declared by GitHub Actions does not replace these
Testcontainers instances. A failure to start Docker or pull the required images
can make many tests report context-loading errors, so look for the first
underlying exception in the Failsafe report rather than treating every later
test error as an independent bug.

When adding or changing backend behavior, aim to cover the right level:

- A focused service or domain rule usually belongs in a unit test next to the
  existing `*Test` classes.
- Persistence, constraints, migrations, and queries should be exercised with
  an integration test ending in `IT`.
- Endpoint behavior, authorization, validation, and response JSON are good fits
  for controller integration tests.
- Cucumber scenarios tagged with `@US_xx` map to the matching `MT-xx` Jira
  story and are imported into Xray. Only story-level acceptance scenarios are
  reported; add the tag when a scenario belongs to a user story.

Use the injected `Clock` in time-sensitive code and tests where the existing
service pattern supports it. Avoid relying on wall-clock timing for business
rules when a fixed clock can make the behavior deterministic.

### Database migrations

Flyway SQL migrations live in
`backend/src/main/resources/db/migration/` and use this naming format:

```text
V<number>__short_descriptive_name.sql
```

For example, the current history includes identity and fleet tables, vehicle
status history, reservations, occupancy alerts, the TimescaleDB telemetry
hypertable, reservation events, and reservation optimistic locking. Migration
versions must be unique across the whole directory. This matters when branches
are merged: two branches can independently choose the same next number, and
Flyway will refuse to start if both versions are present.

For schema changes:

1. Add a new migration with a version higher than every migration already
   present on the target branch.
2. Keep the migration narrowly scoped and describe its purpose in the filename.
3. Do not edit a migration that has already been applied or merged. Add a new
   migration that moves the schema forward instead.
4. Include database integration coverage for important columns, constraints,
   indexes, and data behavior.
5. Run `./mvnw verify` so Flyway applies the full migration history to a clean
   Testcontainers database and Hibernate validates the resulting schema.

The application uses `spring.jpa.hibernate.ddl-auto=validate`; the schema is
managed by Flyway, not generated from entities at runtime. If you change an
entity mapping, include the matching migration in the same contribution.

## Working on the frontend

### How the frontend is organized

The frontend is a React 19 and TypeScript application built with Vite and
Tailwind CSS 4.

- `frontend/src/pages/` contains user-facing screens, grouped into areas such as
  `admin`, `fleet`, `hubs`, `alerts`, `reservations`, and `recommendations`.
- `frontend/src/components/` contains reusable interface elements and shared
  form, table, status, and dialog components.
- `frontend/src/api/` contains typed backend calls and hooks. Keep endpoint
  details here rather than scattering `fetch` calls throughout page markup.
- `frontend/src/test/` contains shared test setup and helpers such as API mocks.
- `frontend/e2e/` contains mocked Playwright browser tests.

`App.tsx` currently maps URL paths to pages with a small path switch and normal
anchor navigation. Keep new route matching consistent with this approach unless
the app is deliberately being migrated to a routing library. Page tests are
usually colocated with the page as `*.test.tsx`.

The Vite development server proxies `/api` to the backend and removes the
prefix. By default it targets `http://localhost:8080`; set `API_URL` to use a
different backend address:

```sh
cd frontend
npm ci
npm run dev
```

For example, if the backend is listening on port 8081:

```sh
API_URL=http://localhost:8081 npm run dev
```

### Frontend checks

Run the same checks as the frontend CI job:

```sh
cd frontend
npm ci
npm run lint
npm test
npm run test:e2e:install   # first run only; downloads Chromium
npm run test:e2e
npm run build
```

The component tests use Vitest and Testing Library. Playwright tests exercise
browser flows and mock API responses, so they do not normally need the backend
to be running. `npm run build` type-checks and bundles the app.

### Full-stack E2E checks

The root `e2e/` suite exercises the real UI, REST API, PostgreSQL, Mosquitto,
and telemetry simulator through an isolated Compose project. From the
repository root (Docker is required):

```sh
cd e2e
npm ci --ignore-scripts
npm run test:e2e:install   # first run only; downloads Chromium
cd ..
bash scripts/run-e2e-fullstack.sh
```

The script starts `movingtrees-e2e` on test-only ports with test-only
credentials, seeds `e2e/seed.sql`, waits for simulator telemetry, and removes
its volumes afterwards. Set `E2E_KEEP=1` to keep the stack for debugging, and
pass a spec path to run a subset, for example
`bash scripts/run-e2e-fullstack.sh tests/telemetry.e2e.ts`. Reports are written
to `e2e/reports/`.

In production, NGINX serves the built single-page application and proxies
`/api/` requests to the backend, removing the `/api` prefix. It also forwards
session cookies and authorization headers and adds the configured security
headers. If a change touches this behavior, run the repository-level proxy
check from the root:

```sh
bash scripts/test-nginx-config.sh
```

That check uses Docker Compose to exercise path rewriting, headers,
unauthenticated API behavior, and server-sent event proxying.

## Working on the simulator

The simulator is Python code under `simulator/`. `config.py` reads and validates
runtime settings, `registry.py` fetches vehicles and hub coordinates from the
backend, `generators/` contains the separate telemetry models, and
`publisher.py` handles MQTT publishing. Keep a new event type aligned with the
shared JSON schema at `schemas/telemetry-event.schema.json` and with the
backend's parser before publishing it.

Python dependency inputs are maintained in `simulator/requirements.in` and
`simulator/requirements-dev.in`; the corresponding `simulator/requirements.txt`
and `simulator/requirements-dev.txt` files are pinned, hash-checked outputs. If
you change a dependency, update the input file and regenerate the compiled
requirements files rather than editing only one generated pin list.

Set up the simulator development dependencies and run its tests from the
repository root:

```sh
python -m venv .venv
source .venv/bin/activate          # Windows: .venv\Scripts\activate
python -m pip install -r simulator/requirements.txt -r simulator/requirements-dev.txt
python -m pytest simulator
```

The tests are under `simulator/tests/`. The MQTT integration test needs a
working Docker/Compose environment. The CI simulator job uses Python 3.12 and
runs `pytest` after installing the pinned requirements.

The simulator reads the fleet registry at startup. Vehicle serials must be
unique, each vehicle must reference a registered hub, and the requested
`VEHICLE_COUNT` cannot exceed the available fleet. Event topics follow
`telemetry/<municipality>/<serial>`; keep payload changes compatible with the
shared schema and backend consumer.

## Tests and continuous integration

The main workflow is `.github/workflows/ci.yml`. It runs on pushes to `dev` or
`main`, pull requests targeting `dev` or `main`, and manual dispatches. A first job
checks the changed paths and runs only the relevant project jobs:

| Job | Main checks |
|---|---|
| Frontend | `npm ci`, lint, Vitest, Playwright, and production build. |
| Backend | Maven `verify`, including unit tests, Testcontainers integration tests, and JaCoCo coverage. |
| Simulator | Install pinned Python requirements and run `pytest`. |
| NGINX proxy | Run `scripts/test-nginx-config.sh` with Docker Compose. |
| Full-stack E2E | Run the root `e2e/` Playwright suite through `scripts/run-e2e-fullstack.sh` with Docker Compose. |

Changes to workflow configuration are set up to trigger the affected CI jobs.
If your change crosses project boundaries, update the workflow's path filter
when needed so the relevant checks do not get skipped. You can manually run
the workflow with `workflow_dispatch` when you need all applicable jobs.

There is a separate `xray-import.yml` workflow that reacts to completed CI runs
and imports the Cucumber scenarios tagged with Jira stories. It needs the
repository's Xray secrets; contributors do not need those secrets to run the
tests locally.

## Making a change

Before you start, check for existing code in the same feature area and look at
the relevant tests. Try to keep each change focused: implement the behavior,
update the API or shared schema when needed, add or adjust tests, and update the
documentation that users or maintainers rely on.

A few project-specific habits help keep changes easy to review:

- Follow the existing naming, formatting, and error-handling style in the
  module you are changing.
- Keep frontend API calls in `src/api/` and reusable UI in `src/components/`.
- Keep backend HTTP concerns in controllers and business rules in services or
  domain types. Use DTOs at the API boundary.
- Add one new, uniquely numbered Flyway migration for a schema change; do not
  rewrite old migrations.
- Keep simulator event payloads consistent with the shared schema and backend
  parser.
- Do not commit credentials, `.env`, generated broker password files,
  `node_modules`, Python virtual environments, or build output.
- If a feature changes observable API behavior, update `docs/api.md` and the
  OpenAPI coverage where appropriate.

The repository's recent history uses short conventional-style commit subjects
such as `feat: ...`, `fix: ...`, `test: ...`, and `docs: ...`, often with a Jira
key such as `[MT-38]`. Please use a clear subject and include the Jira key when
the work is tied to a story.

## Opening a pull request

Use `.github/PULL_REQUEST_TEMPLATE.md` when creating a PR. It asks for a short
description, linked issue, tests included, steps to test, and results. Please
fill in the sections that apply and remove irrelevant placeholders.

Before requesting review:

1. Run the checks for each area you changed. For a cross-cutting change, run
   the checks for every affected area.
2. Review the diff for accidental files, secrets, generated output, and
   unrelated formatting changes.
3. Explain any migration or environment requirements and include clear manual
   test steps if automated tests cannot cover the full behavior.
4. Link the Jira story or issue when there is one, and call out any known
   follow-up work.

The PR checks should be green before merging. If a check fails, include the
first useful error and how you reproduced it when asking for help; a long list
of follow-on context errors often comes from one earlier setup or migration
failure.