# Software Quality Assurance (SQA) Tools

This document records the core SQA tools that are currently configured and used
in the MovingTrees repository, where they live, and how they are exercised
locally and in CI. It reflects the current branch and codebase configuration;
tools that are only declared as unused dependencies are called out separately.

## Quality strategy at a glance

MovingTrees uses a layered, automation-first quality approach:

- **Unit and component tests** cover domain rules, services, UI screens, and
  simulator event generators.
- **Integration tests** exercise real persistence, MQTT, HTTP, and Spring
  wiring with Testcontainers.
- **Acceptance tests** describe user-story behavior in Gherkin/Cucumber.
- **Mocked browser E2E tests** verify UI flows with Playwright and intercepted
  API responses.
- **Full-stack E2E tests** run real browser flows against NGINX, the backend,
  database, MQTT, and simulator through an isolated Compose project.
- **Contract checks** keep telemetry payloads aligned with the shared JSON
  schema.
- **Static analysis and coverage gates** run through ESLint, TypeScript,
  JaCoCo, and SonarCloud.
- **Dependency and security checks** run with OSV-Scanner, Trivy container
  image scanning, and Dependabot.
- **Performance checks** enforce SLO thresholds with k6 through the NGINX proxy.
- **Traceability** links tests to Jira stories through Xray annotations,
  markers, metadata, and JUnit XML import.
- **CI orchestration** runs all applicable checks in GitHub Actions, with a
  path filter that selects only affected areas.

## Tool inventory

| Tool | Area | Purpose in this project | Main configuration / entry point |
| --- | --- | --- | --- |
| JUnit 5 (Jupiter) | Backend | Unit and integration test framework | backend/pom.xml, *Test.java, *IT.java |
| Spring Boot Test, Mockito, AssertJ | Backend | Spring context, MockMvc, mocking, fluent assertions | spring-boot-starter-test, spring-boot-starter-webmvc-test |
| Maven Surefire / Failsafe | Backend | Split unit tests (mvn test) from integration tests (mvn verify) | backend/pom.xml |
| Testcontainers | Backend | Ephemeral TimescaleDB/PostgreSQL and Mosquitto containers for integration tests | PostgresIntegrationTest, MQTT integration tests |
| Awaitility | Backend | Polling assertions for scheduled/asynchronous integration tests | Scheduler and monitor ITs |
| Cucumber 7 + JUnit Platform Suite | Backend | BDD acceptance tests for the user stories | backend/src/test/resources/features/, CucumberAcceptanceIT |
| JaCoCo | Backend | Coverage report and enforced 70% line coverage gate | backend/pom.xml (verify phase) |
| ESLint | Frontend | Static analysis for TypeScript/React code | frontend/eslint.config.js, npm run lint |
| TypeScript (tsc -b) | Frontend | Type checking as part of the production build | npm run build |
| Vitest + Testing Library + jsdom | Frontend | Component and page tests with API mocking | frontend/vite.config.ts, src/**/*.test.tsx |
| @vitest/coverage-v8 | Frontend | V8 coverage with LCOV output for SonarCloud | frontend/vite.config.ts |
| Playwright | Frontend | Browser end-to-end tests in Chromium with mocked APIs | frontend/playwright.config.ts, frontend/e2e/*.e2e.ts |
| Playwright full-stack E2E | Full stack | Browser flows against the real NGINX frontend, backend, PostgreSQL/TimescaleDB, Mosquitto, and simulator | e2e/playwright.config.ts, e2e/tests/*.e2e.ts, scripts/run-e2e-fullstack.sh |
| pytest + pytest-cov | Simulator | Python unit and integration tests plus coverage | simulator/pytest.ini, simulator/tests/, simulator/requirements-dev.txt |
| jsonschema | Simulator | Validate telemetry payloads against the shared schema | schemas/telemetry-event.schema.json, simulator/tests/ |
| SonarCloud | Cross-cutting | Static analysis, coverage aggregation, and quality gate | sonar-project.properties, ci.yml sonar job |
| Xray for Jira | Cross-cutting | Requirements traceability and test execution reporting | @Requirement, pytest.mark.requirements, Vitest metadata, Playwright annotations, xray-import.yml |
| OSV-Scanner | Cross-cutting | Dependency vulnerability scanning | .github/workflows/dependency-vulnerability-scan.yml |
| Trivy | Cross-cutting | Container image vulnerability scanning for the backend, frontend and simulator images | scripts/scan-container-images.sh, .github/workflows/container-image-scan.yml |
| Dependabot | Cross-cutting | Weekly dependency update PRs | .github/dependabot.yml |
| k6 | Performance | Critical-flow load test with hard SLO thresholds | performance/k6/, scripts/run-performance.sh, docs/slo.md |
| NGINX proxy check | Infrastructure | Compose-based assertions for proxying, headers, uploads, and SSE | scripts/test-nginx-config.sh |
| GitHub Actions | Cross-cutting | CI, performance, vulnerability and container image scans, Xray import, deployment | .github/workflows/ |

## How the tools are used

### Backend (Java 21 / Spring Boot)

- **JUnit 5** is the base test framework. Classes ending in Test run through
  Maven Surefire during ./mvnw test, while classes ending in IT are
  excluded from Surefire and run through Maven Failsafe during ./mvnw verify.
- **Spring Boot Test starters** provide the test context, MockMvc, Mockito, and
  AssertJ. Controller integration tests use a random port and real HTTP calls
  (for example AuthControllerIT), while controller/unit tests use mocks or
  MockMvc.
- **Testcontainers** provides clean, disposable dependencies for integration
  tests. PostgresIntegrationTest starts
  timescale/timescaledb:2.18.2-pg16, points Spring at it, enables Flyway, and
  enforces Hibernate schema validation. MQTT integration tests such as
  MqttTelemetryAdapterContractIT and TelemetryMqttTimescaleIT start
  eclipse-mosquitto:2 containers. Docker must be available to run these
  tests.
- **Awaitility** is used where background schedulers or monitors are asserted,
  including ReservationExpirySchedulerIT, MaintenanceDeadlineMonitorIT, and
  MunicipalServiceHealthMonitorIT.
- **Cucumber 7** runs the acceptance suite from
  backend/src/test/resources/features/, wired through
  CucumberAcceptanceIT and CucumberSpringConfiguration. Feature files are
  tagged by user story (@US_01, etc.), and step definitions in
  pt.ua.MovingTree.acceptance use AcceptanceFixture to create isolated
  database data per scenario. The suite covers the main user stories plus
  alternative flows and the payment-adapter contract.
- **JaCoCo** prepares the agent during test execution, generates a report in
  the verify phase, and fails the build if bundle line coverage falls below
  70%. The XML report is consumed by SonarCloud.
- **Pairwise reservation validation** is covered by a 23-row matrix in
  `backend/src/test/java/pt/ua/MovingTree/domain/ReservationValidatorTest.java`.
  Its factors are vehicle activation (active/inactive), all five vehicle
  statuses, battery reading (missing/below/at/above minimum), team-type
  restriction (allowed/restricted), and reservation duration (within/over
  limit). A runtime completeness assertion verifies that every pair of factor
  values appears in the matrix, and each row checks the validator outcome and
  applicable rule.

Commands:
```sh
cd backend
./mvnw test       # unit tests only
./mvnw verify     # package, unit tests, integration tests, JaCoCo check
```

### Frontend (React / TypeScript / Vite)

- **ESLint** runs in CI with a flat config extending the JavaScript and
  TypeScript recommended rules, React Hooks rules, and React Refresh rules. It
  ignores dist, test-results, and playwright-report.
- **TypeScript** is checked by tsc -b inside npm run build; tsconfig.app.json
  also enables noUnusedLocals, noUnusedParameters, and
  noFallthroughCasesInSwitch.
- **Vitest** runs component and page tests from src/**/*.test.tsx. Tests opt
  into jsdom per file with // @vitest-environment jsdom. Testing Library,
  @testing-library/user-event, and the shared mockApi helper are used to
  render screens, interact with controls, and stub fetch. Coverage is
  produced with @vitest/coverage-v8 to frontend/coverage/lcov.info for
  SonarCloud.
- **Playwright** runs browser tests from frontend/e2e/*.e2e.ts in Chromium
  against the Vite dev server on port 5199. Tests intercept API requests with
  page.route, so the backend is not required. Playwright writes a JUnit/Xray
  report through @xray-app/playwright-junit-reporter.
- **Custom Xray Vitest reporter** (frontend/src/test/xray-reporter.ts) is
  loaded in CI via npm test -- --reporter=default --reporter=./src/test/xray-reporter.ts
  and emits JUnit XML containing tests tagged with meta.requirements.

Commands:
```sh
cd frontend
npm ci
npm run lint
npm test
npm run test:e2e:install   # first run only
npm run test:e2e
npm run build
```

### Full-stack E2E (root e2e/)

- The root e2e/ suite uses Playwright in Chromium against the real
  application path: the production NGINX frontend, Spring Boot backend,
  PostgreSQL/TimescaleDB, Mosquitto broker, and Python telemetry simulator.
  Unlike frontend/e2e/, it does not mock API responses.
- scripts/run-e2e-fullstack.sh runs the suite in an isolated Compose project
  named movingtrees-e2e with test-only ports and credentials, so it does not
  need a local .env or touch the development stack. It starts the database,
  broker, backend, and frontend, waits for /api/auth/me through NGINX, seeds
  e2e/seed.sql (municipality, hubs, users, vehicle type, and four vehicles),
  starts the simulator with PUBLISH_RATE=50 and FAULT_PROBABILITY=0, waits
  for the four seeded vehicles to receive usable telemetry, and then runs
  Playwright. It removes the Compose volumes afterwards unless E2E_KEEP=1 is
  set, and prints recent service logs on failure.
- Specs live in e2e/tests/ and currently cover:
  - auth-and-roles.e2e.ts: invalid login, role-specific landing pages and
    sign-out, restricted-route handling, and account activation by an
    administrator.
  - admin-fleet.e2e.ts: a fleet operator registers a hub, vehicle type, and
    vehicle and verifies that they persist.
  - reservation-trip.e2e.ts: a field worker reserves, starts, and ends a
    trip, then sees the resulting occupancy alert and analytics.
  - maintenance-flow.e2e.ts: a reported problem becomes a ticket, a
    technician repairs it, and the vehicle becomes reservable again.
  - telemetry.e2e.ts: live telemetry updates, a fault notification, and its
    automatic maintenance ticket. Helpers in e2e/support.ts include users,
    login flows, and fault injection through the simulator's --inject-fault
    mode.
- e2e/playwright.config.ts runs Chromium with one worker and no retries,
  uses E2E_BASE_URL or http://127.0.0.1:13001, and writes list, JUnit, and
  HTML reports under e2e/reports/ plus traces, screenshots, and videos for
  failures under e2e/test-results/.

Commands:

```sh
cd e2e
npm ci --ignore-scripts
npm run test:e2e:install   # first run only; downloads Chromium
npm run typecheck
cd ..
bash scripts/run-e2e-fullstack.sh
# Optional: run a subset or keep the stack for debugging
bash scripts/run-e2e-fullstack.sh tests/telemetry.e2e.ts
E2E_KEEP=1 bash scripts/run-e2e-fullstack.sh
```

### Simulator (Python)

- **pytest** runs unit tests for generators, configuration, registry, and
  publisher, plus an MQTT integration test that uses a temporary Mosquitto
  Compose service. simulator/pytest.ini sets pythonpath = ..,
  testpaths = tests, and registers the custom requirements marker.
- **jsonschema** (Draft202012Validator) validates telemetry payloads against
  schemas/telemetry-event.schema.json, keeping the simulator output aligned
  with the shared telemetry contract.
- **pytest-cov** is used in CI and SonarCloud runs to generate
  coverage.xml. Dependencies are hash-pinned in simulator/requirements-dev.txt
  and simulator/requirements.txt and regenerated from simulator/requirements*.in.

Commands:
```sh
cd simulator && python -m pytest
pytest -c simulator/pytest.ini --cov=simulator --cov-report=xml
```

### Static analysis, coverage, and quality gate

- **SonarCloud** is configured in sonar-project.properties with sources from
  backend/src/main, frontend/src, and simulator, and tests from
  backend/src/test, frontend/e2e, and simulator/tests. It ingests JaCoCo
  XML, frontend LCOV, and Python coverage XML. The sonar job in ci.yml
  runs backend verify, frontend tests with coverage, and simulator tests
  with coverage before invoking the pinned SonarSource scan action.
  sonar.qualitygate.wait=true makes the job wait for the quality gate result.
  The job requires the SONAR_TOKEN secret and is skipped for Dependabot or
  fork pull requests.

### Requirements traceability and test reporting (Xray)

Tests are linked to Jira stories with MT-xx keys using each area's native
mechanism:

- **Backend:** @Requirement("MT-xx") from
  app.getxray:xray-junit-extensions on JUnit tests. The test-scoped listener
  configured in
  backend/src/test/resources/META-INF/services/org.junit.platform.launcher.TestExecutionListener
  writes annotated tests to backend/target/xray-reports/.
- **Frontend unit/component:** { meta: { requirements: ['MT-xx'] } } on
  Vitest tests, consumed by the custom Xray Vitest reporter.
- **Frontend E2E:** cover(testInfo, 'MT-xx') from frontend/e2e/xray.ts,
  which adds annotations consumed by the Playwright JUnit reporter.
- **Simulator:** @pytest.mark.requirements("MT-xx"), transformed into JUnit
  user_properties by simulator/tests/conftest.py.

The xray-import.yml workflow runs after CI completes, downloads the
*-test-reports artifacts, prunes test cases without a requirements
property, merges them into per-area JUnit files, and imports them into the
Xray MT project. It then runs .github/scripts/xray_story_folders.py to
organize story-linked tests into folders. It requires XRAY_CLIENT_ID and
XRAY_CLIENT_SECRET secrets; those are not needed for local test runs.

### Security and dependency quality

- **OSV-Scanner** runs via the pinned reusable workflow
  google/osv-scanner-action on pushes, pull requests, weekly schedule, and
  manual dispatch. It scans the repository recursively and fails on
  vulnerabilities (fail-on-vuln: true).
- **Trivy** scans container images for OS package and application library
  vulnerabilities. scripts/scan-container-images.sh builds the backend,
  frontend and simulator images from their Dockerfiles and runs the pinned
  Trivy image against them, using vuln scanning only, HIGH and CRITICAL
  severities, --ignore-unfixed and --exit-code 1. Findings fail the scan,
  reports are written to reports/trivy/, and the reusable cache is stored in
  the movingtrees-trivy-cache Docker volume. The script accepts optional image
  names (backend, frontend, simulator) and TRIVY_SEVERITY, TRIVY_REPORT_DIR,
  TRIVY_IMAGE and TRIVY_CACHE_VOLUME overrides. The workflow
  .github/workflows/container-image-scan.yml runs it on relevant pushes and
  pull requests to dev/main, weekly on Mondays, and manual dispatch, then
  uploads reports/trivy/ as an artifact. The runtime stages of the backend,
  frontend and simulator Dockerfiles apply available OS security updates
  during the image build (apt in backend and simulator, apk in frontend), and
  the backend runtime uses eclipse-temurin:21-jre-noble so its base packages
  can be patched and do not include unmanaged Ubuntu 26.04 binaries.
- **Dependabot** checks GitHub Actions, Maven (/backend), npm (/frontend),
  and pip (/simulator) weekly on Mondays.
- **NGINX proxy check** (scripts/test-nginx-config.sh) starts an isolated
  Docker Compose fixture and asserts API path rewriting, Authorization
  forwarding, security headers (HSTS, X-Content-Type-Options,
  X-Frame-Options), unauthenticated 401 behavior, multipart upload limits
  (201 for valid, 413 JSON error for oversized), and SSE streaming. It runs in
  the CI nginx job when relevant files change.

### Performance testing

- **k6** (grafana/k6:2.0.0) drives a critical field-worker flow through the
  NGINX proxy using preview, real, stress, and soak profiles defined in
  performance/k6/config.js. Thresholds cover throughput, flow success, HTTP
  failures, checks, authentication/read/write latency, and end-to-end flow
  durations. Stress ramps from 10 to 40 iterations/s over eight minutes;
  soak sustains 10 iterations/s for 30 minutes. Threshold failures make k6
  exit non-zero.
- scripts/run-performance.sh starts the isolated movingtrees-perf Compose
  stack, seeds the performance fleet, publishes initial battery telemetry,
  waits for readiness, runs k6, and stores a JSON summary under
  performance/results/.
- .github/workflows/performance.yml exposes this manually through
  workflow_dispatch with a profile choice and uploads results. The SLO table,
  run instructions, and calibration record are in docs/slo.md.

### CI orchestration and path filtering

.github/workflows/ci.yml runs on pushes to main, pull requests to dev or
main, and manual dispatches. A changes job inspects the changed paths and
enables only the affected jobs (frontend, backend, simulator, nginx,
fullstack), while the sonar job runs the cross-cutting analysis. The fullstack
job installs Chromium, runs scripts/run-e2e-fullstack.sh, and uploads
e2e/reports/ and e2e/test-results/; the other project jobs upload their
test reports as artifacts for the Xray import workflow.
