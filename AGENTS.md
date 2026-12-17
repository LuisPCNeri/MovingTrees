# Repository Agent 

These instructions apply to work across the MovingTrees repository. Follow any
more specific instructions in a directory if they are added later. Keep
changes focused, inspect the existing implementation before editing, and use
the commands and conventions documented here as the default workflow.

## Project layout

- `backend/` contains the Java 21 / Spring Boot REST API, Flyway migrations,
  and Java unit and integration tests.
- `frontend/` contains the React, TypeScript, and Vite application, API client
  modules, component tests, and mocked Playwright browser tests.
- `e2e/` contains the full-stack Playwright suite that runs against the real
  Compose stack, plus its isolated seed and configuration.
- `simulator/` contains the Python telemetry simulator, fleet registry client,
  MQTT publisher, and telemetry generators.
- `schemas/telemetry-event.schema.json` defines the telemetry event contract
  shared by the simulator and backend.
- `mosquitto/` contains the MQTT broker configuration, startup script, and ACL.
- `compose.yaml` starts the local application stack.
- `performance/` contains the k6 critical-flow load tests, performance fixture,
  and isolated Compose services.
- `docs/` contains API, AI-use, SLO, and project documentation.
- `.github/workflows/` contains CI, quality, performance, Xray reporting, and
  deployment workflows.

## Operational rules

1. Read the relevant source, tests, and configuration before changing behavior.
   Preserve existing module boundaries and avoid unrelated refactors.
2. Keep credentials, tokens, private keys, real user data, and local `.env`
   files out of the repository. Use environment variables and placeholders in
   examples.
3. Keep changes compatible across connected components. API contract changes
   may require backend DTO/controller changes, frontend API updates, tests, and
   `docs/api.md` updates. Telemetry changes must keep the JSON schema, simulator,
   and backend parser in sync.
4. Do not silently skip a failing check or change a test to hide a product bug.
   If a check cannot run because a required tool or service is unavailable,
   report that limitation and the exact command.
5. Do not add a dependency, workflow permission, or runtime service without a
   clear need. Pin or lock dependencies using the existing package manager
   files. New third-party GitHub Actions and reusable workflows should use a
   full commit SHA, with a readable release comment.
6. Follow `docs/ai_policy.md` when using generative AI. The contributor remains
   responsible for correctness, security, licensing, and review of the result.

## Build and test commands

Run commands from the indicated directory. Docker is needed for the full local
stack and for integration tests that use Testcontainers or Compose.

### Backend

```sh
cd backend
./mvnw test       # unit tests
./mvnw verify     # package, unit tests, integration tests, and JaCoCo check
```

On Windows, use `mvnw.cmd`. Tests ending in `IT` are run by Maven Failsafe as
part of `verify`; `test` alone does not run them. Integration tests extend
`PostgresIntegrationTest` and start a TimescaleDB Testcontainer. MQTT integration
tests may also start Mosquitto containers. Run them with Docker available.
JaCoCo enforces the configured 70% line-coverage minimum.

### Frontend

```sh
cd frontend
npm ci
npm run lint
npm test
npm run test:e2e:install   # first run only
npm run test:e2e
npm run build
```

The Vite development proxy sends `/api` requests to `http://localhost:8080` by
default. Set `API_URL` when the backend listens elsewhere, for example:

```sh
API_URL=http://localhost:8081 npm run dev
```

### Full-stack E2E

```sh
cd e2e
npm ci --ignore-scripts
npm run test:e2e:install   # first run only
cd ..
bash scripts/run-e2e-fullstack.sh
```

The root `e2e/` suite runs the real NGINX frontend, backend, PostgreSQL,
Mosquitto, and simulator through the isolated `movingtrees-e2e` Compose project.
It uses test-only credentials and ports, seeds `e2e/seed.sql`, and removes its
volumes when finished. Set `E2E_KEEP=1` to keep the stack for debugging and
pass a spec path to run a subset. Reports go to `e2e/reports/`.

### Simulator

From the repository root:

```sh
python -m venv .venv
source .venv/bin/activate          # Windows: .venv\Scripts\activate
python -m pip install -r simulator/requirements.txt -r simulator/requirements-dev.txt
python -m pytest simulator
```

The simulator MQTT integration test requires Docker Compose. CI uses Python
3.12 and installs the pinned requirements before running `pytest`.

### NGINX proxy check

From the repository root, run this when changing the frontend proxy, API
rewrites, security headers, or related Compose test files:

```sh
bash scripts/test-nginx-config.sh
```

It uses Docker Compose to check API rewriting, headers, unauthenticated API
behavior, and SSE proxying.

### Performance load test

From the repository root (Docker is required):

```sh
PERF_PROFILE=preview bash scripts/run-performance.sh
bash scripts/run-performance.sh   # real SLO profile (default)
```

The SLO values and flow are documented in docs/slo.md. The tests run through
the NGINX proxy in an isolated Compose project and write summaries under
performance/results/.

### Whole local stack

```sh
cp .env.example .env
# Replace placeholder secrets in .env before starting services.
docker compose up --build
```

Never commit `.env` or generated credentials. `docker compose down -v` deletes
the local database volume; use it only when you intend to reset local data.

## Code organization and style

### Backend

Production Java sources are under
`backend/src/main/java/pt/ua/MovingTree/` and are organized by responsibility:

- `controllers`: HTTP endpoints and web-layer coordination.
- `dtos`: request and response types; do not expose JPA entities as API
  responses.
- `services`: application use cases and transaction boundaries.
- `domain`: reusable business rules and domain concepts.
- `entities`: JPA persistence mappings and entity behavior.
- `repositories`: Spring Data access and database queries.
- `security`: caller identity and access guards.
- `exceptions`: application/domain error types.
- `config`, `enums`: configuration and shared enumerated values.
- `services/telemetry`: telemetry parsing, processing, storage, and live updates.

Keep controllers thin. Put business decisions in domain types or services,
database access in repositories, and API validation at the request boundary.
Use the existing exception mapping for consistent HTTP errors. Inject `Clock`
for time-sensitive behavior when following the existing service patterns.

### Frontend

Keep page-level screens in `frontend/src/pages/`, grouped by product area.
Shared UI belongs in `frontend/src/components/`; backend calls and API types
belong in `frontend/src/api/`. Place component and page tests alongside the
implementation as `*.test.tsx`, and use the helpers in `frontend/src/test/`.
Browser flows belong in `frontend/e2e/`.

The current application uses a path switch in `App.tsx` and plain anchor
navigation. Do not add a routing library for a single route without a clear
need; follow the existing routing approach unless the team intentionally
changes it. Preserve accessible labels, keyboard behavior, and the existing
Tailwind design tokens.

### Simulator and telemetry

Keep environment parsing and validation in `simulator/config.py`, fleet loading
in `simulator/registry.py`, MQTT publishing in `simulator/publisher.py`, and
individual event behavior in `simulator/generators/`. Validate telemetry
payloads against `schemas/telemetry-event.schema.json` and keep backend parsing
compatible. Preserve pinned hashes in generated requirements files; update
`simulator/requirements.in` or `simulator/requirements-dev.in` and regenerate
their compiled counterparts when dependencies change.

### General style

- Match the naming, formatting, and error-handling style already used in the
  touched module.
- Prefer small, explicit changes over clever abstractions or broad rewrites.
- Name tests for behavior and edge cases, not implementation details alone.
- Do not add brittle sleeps or wall-clock assumptions to tests when a fixed
  clock, await condition, or deterministic test seam is available.
- Update the relevant documentation when behavior, configuration, or setup
  changes.

## Database migration rules

Flyway migrations live at
`backend/src/main/resources/db/migration/` and use
`V<number>__descriptive_name.sql` filenames.

- Check the entire migration directory and the target branch before choosing a
  version. Every version must be unique, including after merges.
- Add a new forward migration for schema changes. Never edit a migration that
  has been applied or merged.
- Keep migrations safe for existing rows; provide defaults or explicit data
  transformations when adding required columns.
- Update the matching entity and schema/integration tests in the same change.
- The application uses Flyway for schema changes and Hibernate `validate` for
  checking mappings. Do not rely on Hibernate to create or alter production
  tables.

The current migration history includes the identity and fleet schemas,
reservation constraints, vehicle and reservation histories, occupancy alerts,
TimescaleDB telemetry, and optimistic locking. When merging branches, resolve
version collisions before running the integration suite.

## CI and pull requests

`.github/workflows/ci.yml` runs CI for pushes to `dev` or `main`, pull requests to `dev`
or `main`, and manual dispatches. A changed-path job selects the frontend,
backend, simulator, and NGINX checks. If a change adds a new source or config
path that should trigger a job, update the path filter in the same pull request.
The Xray import workflow runs after qualifying CI completions and needs its
repository secrets; local development does not require those secrets.

Use the repository pull request template. Include the issue/story when
available, a concise explanation of behavior, relevant tests, exact manual
steps, and any migration or environment impact. Recent commits use concise
conventional-style subjects such as `feat:`, `fix:`, `test:`, and `docs:`, often
with the Jira key (for example, `[MT-38]`).

## Definition of Done

A change is ready for review when all applicable items are true:

- [ ] It meets the requested behavior and does not include unrelated changes.
- [ ] Validation, authorization, error handling, and edge cases are covered
      where they apply.
- [ ] Tests are added or updated at the appropriate layer; failing tests were
      not removed or weakened to make the build pass.
- [ ] Relevant checks pass: backend `./mvnw verify`, frontend lint/tests/build,
      simulator pytest, and/or the NGINX proxy check, depending on the files
      changed.
- [ ] Required Docker/Testcontainers services were available for the relevant
      integration tests, or any environment limitation is reported accurately.
- [ ] Database changes include a unique forward-only Flyway migration and
      matching entity/schema coverage.
- [ ] API, telemetry schema, UI, and documentation are updated together when
      the change affects those contracts.
- [ ] No secrets, local environment files, generated credentials, or unrelated
      build artifacts are included.
- [ ] The diff is reviewed for accidental changes and the pull request template
      is filled in.
