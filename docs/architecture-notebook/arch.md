# Project Architecture – MovingTrees Light-Mobility Fleet-as-a-Service Platform

## 1. Initial Plan
### 1.1 Overview

MovingTrees was planned from the start as a Light-Mobility Fleet-as-a-Service platform focused on supporting the maintenance and preservation of urban green spaces, including public parks, gardens and recreational areas. In the planned scenario, a municipality contracts MovingTrees to provide and manage a fleet of electric bicycles, cargo bikes and utility tricycles. The fleet is distributed across hubs located near parks and green spaces, so municipal workers can find a suitable vehicle, check its characteristics and battery level, reserve it and manage their trips.

The platform is intended to cover the whole service: user and access management, fleet and vehicle lifecycle, hub management and vehicle distribution, vehicle discovery and recommendation, reservations and trips, deposits and overtime charges through a test payment adapter, an independent telemetry simulator, telemetry integration and real-time monitoring, maintenance management, municipal rules of use, and performance indicators and dashboards.

Every component is planned to run in its own Docker container, which keeps the services isolated, portable and easy to deploy together. The system is divided into three logical parts: a telemetry ingestion pipeline made up of the fleet telemetry simulator, the MQTT broker, the Spring Boot REST API and the database; a presentation layer, which is the React web interface used by field workers, operators, technicians and municipal administrators; and a single entry point, the Nginx reverse proxy, placed in front of the user-facing services.

### 1.2 Planned Actors and Roles

- **Field worker (Paulo).** Browses available vehicles by hub and type, filters by load and autonomy, requests a recommendation, makes reservations, starts and ends trips, reviews active and past trips and reports vehicle problems with an optional photo.
- **Fleet operator (André).** Registers vehicle types and vehicles, manages the vehicle lifecycle and activation, registers hubs and transfers vehicles, monitors hub occupancy and alerts, manages maintenance tickets, assigns them to technicians and follows the live fleet.
- **Field technician (Pedro).** Works from a phone, sees the tickets assigned to him sorted by urgency and deadline, records inspections, repairs and battery swaps, and closes tickets.
- **Municipal administrator / client manager (Francisca).** Manages users, roles, teams and account activation within her municipality, defines the municipal rules of use, configures deposit and overtime values, consults payment history and monitors service and system indicators.
- **Platform administrator.** Operates the platform and monitors that the application and its services are working correctly.

Access is planned to be role-based and scoped by municipality, so each actor only sees and does what their role allows and data from one municipality is not visible to another.

### 1.3 Planned Components

**User UI.** The user interface will be a single-page web application built with React and Vite, running in its own container. It will provide role-specific views: vehicle discovery and recommendations, reservations and trips for field workers; fleet, hub and maintenance management for operators; a mobile-oriented ticket list for technicians; and user, rules, payment and dashboard views for municipal administrators. The UI will not talk to the API or the database directly; every request will go through the reverse proxy.

**Reverse Proxy.** The reverse proxy will be a separate Nginx container acting as the single entry point to the system. It will receive all external HTTP traffic and route it to the appropriate internal service: requests for the web interface will go to the UI container, and API requests will go to the REST API. This way the internal services do not need to be exposed to the outside world, which reduces the attack surface. The proxy is also the natural place to handle cross-cutting concerns such as TLS termination, compression, CORS headers and rate limiting.

**REST API.** The REST API will be the core of the backend and is planned to be built with Spring Boot. It will expose the HTTP API for authentication, users and teams, vehicle types and vehicles, hubs, reservations, trips, payments, maintenance, municipal rules and dashboards. It will also consume telemetry through a replaceable port/adapter, so another simulator implementation can be plugged in without changing the business logic. On ingestion it will validate events, update vehicle state, store telemetry history, block vehicles with insufficient battery or open faults, create maintenance tickets automatically from telemetry faults and notify operators. Scheduled checks will expire uncollected reservations, verify hub occupancy and maintenance deadlines, and monitor service health. The API will communicate with TimescaleDB in both directions and will receive HTTP traffic exclusively through the reverse proxy.

**MQTT Publish/Subscribe Broker.** The MQTT broker is intended to be the messaging backbone of the platform. It will receive telemetry messages from the simulator and forward them to every client subscribed to the relevant topics, which in this design is the REST API. MQTT is a lightweight publish/subscribe protocol designed for IoT scenarios, so it handles many small, frequent messages efficiently. Using a broker means producers and consumers never communicate directly, so additional vehicles, municipalities or consumers can be added without changing the backend code.

**Fleet Telemetry Simulator.** The simulator will be an independent Python service in its own container that replaces the sensors of real vehicles. It will generate battery-level updates, GPS positions and movement between hubs, lock/unlock states, and fault events and abnormal conditions, and publish them through MQTT. The publication rate and the number of simulated vehicles will be configurable for load tests, and the simulator is expected to keep publishing even if the platform is stopped or restarted. Each event will identify the vehicle and its municipality so the platform can associate it with the correct fleet.

**TimescaleDB.** TimescaleDB will be the persistent storage layer. It is an extension of PostgreSQL optimized for time-series data, which makes it a good fit for continuous streams of timestamped vehicle telemetry. It will also hold the relational fleet data: municipalities, teams, users, hubs, vehicles, reservations, trips, maintenance tickets, alerts, notifications and the payment ledger. Features such as hypertables, automatic partitioning by time, compression, continuous aggregates and retention policies should allow the system to handle large volumes of data while keeping time-range queries fast. Only the REST API is meant to access the database, which prevents any other service from reaching the data directly.

**Test Payment Adapter.** Payments will be handled by a test adapter isolated from the business logic. It will record deposits against the worker's team account when a reservation or immediate use starts, release the deposit when the vehicle is returned correctly, and charge overtime when a trip exceeds the municipality's maximum duration. No real money will be transferred. Replacing the adapter with another test implementation should not change the business logic, and the payment history will remain traceable per team, worker and vehicle.

### 1.4 Planned Functional Scope

The planned scope follows the epics defined for the project:

1. **User and access management.** Register and authenticate users, assign roles and municipal teams, manage account activation, and enforce role and municipality restrictions.
2. **Fleet and vehicle lifecycle management.** Maintain vehicle types (battery capacity, maximum load, autonomy), register, edit and remove vehicles, activate/deactivate them and enforce valid lifecycle transitions.
3. **Hub management and vehicle distribution.** Register hubs with their location and green space, assign and transfer vehicles, show occupancy against municipal limits and alert the operator when a hub is below its minimum or above its maximum.
4. **Vehicle discovery and recommendation.** Browse and filter bookable vehicles by hub, type, load and autonomy; recommend vehicles based on required load and estimated distance; exclude vehicles with low battery, pending maintenance or team restrictions.
5. **Reservations and trips.** Create scheduled or immediate reservations, prevent overlapping and concurrent bookings, cancel and expire reservations, start and end trips at authorized hubs, and update vehicle availability automatically.
6. **Payments.** Charge deposits and overtime through the test adapter, bill the worker's team account and expose payment history per team.
7. **Fleet telemetry simulator.** Generate battery, GPS, movement, lock and fault telemetry with configurable rate and fleet size and publish it over MQTT.
8. **Telemetry integration and real-time monitoring.** Consume telemetry through a replaceable adapter, update vehicle state, store history, block reservations for low battery or faults, and show live status to the operator.
9. **Maintenance management.** Create tickets manually, from field reports or automatically from telemetry faults; assign them to technicians; track status and interventions; notify operators when a deadline is near or exceeded; and keep maintenance history per vehicle.
10. **Municipal rules of use.** Configure maximum trip duration, minimum battery to book, allowed vehicle types per team or role, hub occupancy limits, deposit and overtime values, and apply them only within the municipality.
11. **Performance indicators and dashboards.** Show fleet usage, ready-to-use share against the agreed target, trips per day, repair time, hub distribution, API latency, error rate and telemetry delay, with filters by period and hub.

### 1.5 Planned Data Flows

**Telemetry ingestion.** The independent simulator generates an event for a vehicle, including the municipality and vehicle identifiers, and publishes it through MQTT. The broker delivers the message to the REST API, which consumes it through the telemetry adapter, validates it and stores it in TimescaleDB. The API updates the vehicle's latest known state and reacts to the event: low battery or a fault can make the vehicle unavailable, a fault can open a maintenance ticket, and the operator can see the change in the live fleet view. This flow is asynchronous and decoupled by the broker.

**Query and command flow.** A user opens the web interface, which sends HTTP requests to the reverse proxy. The proxy forwards API requests to the REST API. The API authorizes the session, applies the caller's role and municipality, reads or writes the relational schema and TimescaleDB, and returns the result through the proxy to the UI, where it is rendered as status, charts, tables or dashboards.

**Reservation, trip and payment flow.** A field worker browses or requests a recommendation, then creates a reservation. The API checks availability, municipal rules, battery, maintenance restrictions and concurrent bookings, and records the deposit through the test payment adapter against the team account. Starting the trip moves the vehicle to in use; ending it at an authorized hub records the distance and duration, releases the deposit, charges overtime when applicable, moves the vehicle and recalculates hub occupancy.

**Maintenance flow.** A fault event, an operator registration or a field report creates a maintenance ticket with a severity and repair deadline. The operator assigns it to a technician, the technician records interventions, and closing the ticket restores the vehicle's availability when no other restriction remains. Deadline checks produce notifications before or after the agreed time.

**Background checks.** Scheduled processes expire uncollected reservations, synchronize vehicle states, verify hub occupancy against municipal limits, check maintenance deadlines and monitor API error rate and telemetry delay, generating alerts and notifications for the responsible users.

### 1.6 Planned Technology Stack

The frontend is planned with React, Vite, TypeScript and Tailwind CSS, and Nginx will provide the reverse proxy layer. The backend will be a Spring Boot application written in Java 21. Messaging will be handled by an MQTT broker (Mosquitto), and persistence by TimescaleDB on top of PostgreSQL. The fleet telemetry simulation will be written in Python, and all services will be packaged and orchestrated with Docker Compose.

### 1.7 Planned Communication Protocols

The simulator will communicate with the broker over MQTT, and the broker will deliver messages to the REST API over MQTT as well. The REST API will communicate with TimescaleDB using SQL over JDBC. The user interface and the reverse proxy will exchange traffic over HTTP or HTTPS, and the reverse proxy will forward API requests to the REST API over HTTP. The test payment adapter is an internal component of the backend and does not communicate with a real payment provider.

## 2. Current Architecture

### 2.1 Overview

MovingTrees is implemented as a multi-municipality fleet management platform with telemetry ingestion, live monitoring and operational workflows. The local stack in compose.yaml runs five services: database (TimescaleDB 2.18.2-pg16), backend (Spring Boot 4.1.2 on Java 21), frontend (React 19 built with Vite 8 and served by Nginx), broker (Eclipse Mosquitto 2) and simulator (Python 3.12). Users sign in with an HTTP session and operate the fleet according to their role. The backend owns all business logic and data access; the frontend is a static single-page application that reaches it through Nginx. The simulator discovers the registered fleet from the backend and then publishes telemetry to Mosquitto, which the backend consumes.

In Compose, the host ports 3000 (frontend), 8081 (backend), 5433 (PostgreSQL) and 1883 (MQTT) are published for local development and testing. The architectural entry point is still the Nginx server inside the frontend container: the browser calls /api/..., Nginx removes the /api prefix, and the request reaches the backend. Direct access to the backend, database and broker is a development convenience, not part of the deployed user path. The frontend container combines the user interface and the reverse proxy that the initial plan treated as separate containers.

### 2.2 Components

**Database.** A TimescaleDB container stores both the relational domain model and the time-series telemetry. Flyway migrations V1–V31 are the source of truth for the schema, and Hibernate runs with ddl-auto=validate. The schema covers municipalities, teams, users, vehicle types, hubs, vehicles, reservations and their histories, trips, maintenance tickets, interventions, SLA rules and deadlines, occupancy and service alerts, in-app notifications, municipal rules and payment configuration, team payment accounts and a payment ledger. The telemetry_event table is a hypertable partitioned by event_time into one-day chunks, with a unique dedupe index on (vehicle_id, event_type, event_time), time-range indexes and a 30-day retention policy. The vehicle table keeps the latest GPS position, lock state, fault, battery level and last_seen_at, so current state can be read without scanning telemetry. Dashboard KPI views support the operator and municipal dashboards.

**Backend.** The Spring Boot REST API lives under pt.ua.MovingTree and is organized into controllers, dtos, services, domain, entities, repositories, security, exceptions, config, enums and the services/telemetry package. It exposes endpoints for authentication, users and teams, vehicle types, vehicles, fleet summary, hubs, alerts, reservations, recommendations, trips, maintenance tickets and interventions, technicians, payments and the ledger, notifications, municipal rules and payment configuration, and dashboards. Authentication uses POST /auth/login, which creates a JSESSIONID HTTP session; operations are authorized by session role (MUNICIPAL_ADMINISTRATOR, FLEET_OPERATOR, FIELD_WORKER, FIELD_TECHNICIAN, CLIENT_MANAGER, PLATFORM_ADMIN) and scoped by municipality. The simulator endpoint GET /internal/simulator/fleet uses a shared X-Simulator-Api-Key instead of a session.

The telemetry pipeline is made of MqttTelemetryAdapter → TelemetryMessageParser → TelemetryEventProcessor, behind the replaceable TelemetrySource port. TelemetryHistoryService serves GET /vehicles/{id}/telemetry, and LiveFleetStreamService serves the SSE stream GET /fleet/live/stream. VehicleRecommendationEngine filters and ranks bookable vehicles by team restrictions, battery, load and autonomy. Trip charges go through the TripPaymentProcessor port, implemented by LedgerTestPaymentAdapter, which records deposit holds, deposit releases and overtime charges in the ledger against the team account. Scheduled components handle reservation lifecycle, maintenance deadlines, hub occupancy alerts and municipal service health (API error rate and telemetry delay). In-app notifications are persisted for faults, automatically created tickets, maintenance deadlines and service alerts. AutomaticMaintenanceTicketService creates tickets from telemetry faults, and FaultHandler, AvailabilityRecomputationService and HubOccupancyMonitor keep vehicle and hub state consistent with events.

**Broker.** Eclipse Mosquitto 2 is the MQTT broker. Anonymous access is disabled; at container startup entrypoint.sh generates the password file from MQTT_SIMULATOR_PASSWORD and MQTT_VIEWER_PASSWORD. The ACL grants user simulator write access to telemetry/# and user viewer read access to telemetry/#. The simulator connects as simulator, and the backend connects as viewer, so the broker is the only path for telemetry.

**Simulator.** The Python 3.12 simulator calls the backend registry endpoint with the simulator API key at startup and validates the returned vehicles and hub coordinates. It then runs GPS, battery, lock and fault generators at a configurable aggregate rate (PUBLISH_RATE, VEHICLE_COUNT, FAULT_PROBABILITY). GPS movement advances at 4 m/s with a 60-second dwell at each hub, battery drains while moving and charges at hubs, and lock state follows movement. Every payload is validated against schemas/telemetry-event.schema.json and published with QoS 1 to telemetry/<municipality>/<serial>. A --inject-fault mode publishes one validated fault for a specific registered vehicle.

**Frontend.** The UI is a React 19 single-page application built with Vite 8, TypeScript 6 and Tailwind CSS 4. Navigation is a path switch in App.tsx with plain anchor links rather than a routing library. Pages are grouped by product area: fleet dashboards and vehicle management, live fleet, hubs, vehicle browsing, reservations, trips, alerts, notifications, recommendations, and administration of users, municipal rules and payment configuration. The app relies on the JSESSIONID session cookie and calls the API through the same origin.

**Nginx.** The frontend container runs nginxinc/nginx-unprivileged on port 8080. It serves the built SPA, falls back to index.html for client-side paths, and proxies /api/ to http://backend:8080/ while stripping the /api prefix. It forwards the session cookie and the Authorization header, adds HSTS, X-Content-Type-Options: nosniff and X-Frame-Options: DENY, limits request bodies to 6 MB, and uses a dedicated location with buffering disabled and a long read timeout for the SSE endpoint /api/fleet/live/stream. In development, Vite provides an equivalent /api proxy to the backend.

### 2.3 Data Flows

**Telemetry ingestion.** The simulator first fetches GET /internal/simulator/fleet from the backend, authenticating with X-Simulator-Api-Key, and validates the vehicles and hubs. For each generated event it validates the payload against the shared JSON schema and publishes it with QoS 1 to telemetry/<municipality>/<serial>. Mosquitto delivers the message to the backend's viewer subscription on telemetry/+/+, also at QoS 1. TelemetryMessageParser checks the topic shape, schema version, that the topic municipality and vehicle serial match the payload, the event type, the timestamp (future-dated events are rejected) and the event-specific fields, ranges and fault severity combinations. TelemetryEventProcessor discards events for unknown vehicles, municipality mismatches and duplicates, then persists accepted events in telemetry_event. If the event is at least as new as the vehicle's last_seen_at, it updates the vehicle's current state and metadata; battery readings are also kept in an in-memory BatteryTelemetryStore for reservation checks. Fault events create an automatic maintenance ticket and notify operators, and availability is recomputed after every accepted event. State changes publish VehicleTelemetryUpdatedEvent; after the transaction commits, LiveFleetStreamService pushes the updated vehicle to subscribed fleet operators over SSE and keeps a short per-municipality buffer for Last-Event-ID reconnection.

**Query and command flow.** The browser loads the SPA from Nginx. API calls go to /api/..., Nginx rewrites them to the backend, and the backend authorizes the session, runs the corresponding service and reads or writes PostgreSQL/TimescaleDB. Responses return as JSON through Nginx. The live fleet page uses text/event-stream, and Nginx disables buffering for that location. Historical telemetry is queried through GET /vehicles/{id}/telemetry, which returns raw events for ranges up to one hour and time-bucketed aggregates for longer ranges.

**Reservation, trip and payment flow.** A field worker creates a reservation through the API, which checks the municipal rules, vehicle state, battery, maintenance restrictions, team restrictions and overlapping bookings. ReservationCreationService records the deposit hold through LedgerTestPaymentAdapter. ReservationCancellationService and ReservationLifecycleScheduler release the deposit when a reservation is cancelled or expires. TripLifecycleService starts the trip, moves the vehicle to IN_USE, records the distance and duration when the trip ends at an authorized hub, releases the deposit, charges overtime when the maximum duration is exceeded, transfers the vehicle to the destination hub and recalculates occupancy for the origin and destination. RecommendationService serves the field-worker recommendation view.

**Maintenance flow.** AutomaticMaintenanceTicketService maps telemetry faults to maintenance tickets, while TicketsController and FieldProblemReportService handle manual and field reports. MaintenanceTicketStatusService enforces valid transitions, MaintenanceInterventionService records inspections, repairs and battery swaps, and MaintenanceDeadlineMonitor produces deadline notifications. Closing the last open ticket allows AvailabilityRecomputationService to make the vehicle bookable again when no other blocker remains.

**Scheduled and background flows.** ReservationLifecycleScheduler expires uncollected reservations, completes ended reservations and moves vehicles between AVAILABLE and RESERVED. MaintenanceDeadlineMonitor checks SLA deadlines, HubOccupancyMonitor raises and clears occupancy alerts, and MunicipalServiceHealthMonitor evaluates API error rate and telemetry delay per municipality and notifies administrators. The resulting alerts and notifications are persisted for the UI.

**Simulator registry flow.** The simulator depends on the backend and database at startup. It retries the registry endpoint, then refuses to start if the fleet or hubs are invalid or if VEHICLE_COUNT exceeds the number of registered vehicles.

### 2.4 Technology Stack

- **Backend:** Java 21, Spring Boot 4.1.2 (Web MVC, Data JPA, Validation, Flyway, springdoc OpenAPI 3.2.1), Eclipse Paho MQTT client 1.2.5, Lombok, PostgreSQL JDBC driver and Spring Security Crypto for password hashing.
- **Frontend:** React 19, TypeScript 6, Vite 8, Tailwind CSS 4 and lucide-react; Node 24 for the build; nginxinc/nginx-unprivileged:alpine for serving and proxying.
- **Database:** TimescaleDB 2.18.2 on PostgreSQL 16.
- **Broker:** Eclipse Mosquitto 2 with password authentication and topic ACLs.
- **Simulator:** Python 3.12 with paho-mqtt and jsonschema, using pinned hashed requirements.
- **Orchestration:** Docker Compose, with per-service Dockerfiles for the backend, frontend and simulator.
- **Testing:** JUnit, Testcontainers, WireMock, Playwright and Cucumber on the backend; Vitest, Testing Library and Playwright on the frontend; pytest and Mosquitto containers on the simulator.

### 2.5 Communication Protocols

- **Simulator → backend:** HTTP/JSON over GET /internal/simulator/fleet, authenticated by the X-Simulator-Api-Key header.
- **Simulator → Mosquitto:** MQTT with username/password, publishing at QoS 1.
- **Mosquitto → backend:** MQTT with username/password, subscribing to telemetry/+/+ at QoS 1.
- **Backend → database:** SQL over JDBC through Spring Data JPA, with Flyway managing migrations.
- **Browser → Nginx:** HTTP or HTTPS. In local Compose it is HTTP on port 3000; TLS termination is expected in deployment.
- **Nginx → backend:** HTTP on the internal Compose network, rewriting /api/... to ....
- **Backend → browser (live updates):** Server-Sent Events (text/event-stream), proxied by Nginx with buffering disabled.
- **Backend integrations:** in-app notifications are stored in the database; there is no external e-mail or push channel, and the test payment adapter records ledger entries without contacting a real provider.

## 3. Differences from the Initial Plan

The implementation preserved the planned Light-Mobility Fleet-as-a-Service domain and the main component boundaries, but several implementation details differ from the I1/I2 plan:

- The initial plan showed the user UI and the reverse proxy as separate containers. In the implementation, the frontend image builds the React application and serves it with Nginx, combining the UI and the proxy in the frontend service. The local stack therefore has five services instead of six.
- The initial plan expected the telemetry simulator to keep publishing independently even if the platform was stopped. In the implementation, the simulator fetches the fleet and hub registry from the backend at startup and depends on it; it can only start after the backend and database are available.
- The reverse proxy is bundled with the frontend, and Compose publishes backend, database and MQTT ports directly for local development and tests. The "single entry point" is therefore a deployment property rather than a strict local one.
- Not all planned cross-cutting proxy features were implemented. Security headers and SSE-aware proxying are present, but TLS termination, compression, CORS handling and rate limiting are left to the deployment environment; the application is same-origin and uses session cookies.
- Live fleet updates were implemented with Server-Sent Events, including reconnection support with Last-Event-ID and a short per-municipality update buffer.
- Telemetry history is available through GET /vehicles/{id}/telemetry, with raw events for ranges up to one hour and time-bucketed aggregates (5 minutes, 1 hour or 1 day) for longer ranges.
- The MQTT broker is secured with per-role credentials and ACLs: the simulator writes and the backend reads telemetry. The initial plan did not specify broker authentication.
- The backend now includes scheduled background work for reservation lifecycle, maintenance deadlines, hub occupancy and municipal service health, plus persisted in-app notifications. The plan described these behaviours but not their concrete scheduling model.
- Payments use the TripPaymentProcessor port with LedgerTestPaymentAdapter and persisted ledger entries, including deposit holds, releases and overtime charges against team accounts. This follows the planned test adapter but adds a persistent ledger.
- The technology baseline moved to current versions: Java 21 and Spring Boot 4.1.2, React 19 and Vite 8, and Python 3.12. TimescaleDB stores both time-series telemetry and the relational schema, with daily chunks, a dedupe index and a 30-day telemetry retention policy.
