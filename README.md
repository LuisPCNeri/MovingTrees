# MovingTrees - TQS Group Assignment


## Project's abstract

MovingTrees is a fleet-as-a-service platform that helps municipalities maintain urban green spaces with electric bicycles, cargo bikes and utility tricycles. Vehicles are distributed across hubs near parks and gardens, where municipal workers can find a suitable vehicle, check its battery and capacity, reserve it and manage their trips. Operators manage the fleet, the hubs and maintenance, while a telemetry simulator generates battery, GPS, lock and fault data to keep vehicle status up to date. The municipality gets a clear view of fleet usage, availability and operational performance.

## Team
| Role | Name | NMEC |
|---|---|---|
| **Team Manager** | Inês Batista | 124877 |
| **Product Owner** | Maria Quinteiro | 124996 |
| **QA** | Luís Correia | 125264 |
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