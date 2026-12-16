#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

export COMPOSE_PROJECT_NAME="${E2E_COMPOSE_PROJECT:-movingtrees-e2e}"
export POSTGRES_DB="${POSTGRES_DB:-movingtrees}"
export POSTGRES_USER="${POSTGRES_USER:-movingtrees}"
export POSTGRES_PASSWORD="${POSTGRES_PASSWORD:-movingtrees}"
export MQTT_SIMULATOR_PASSWORD="${MQTT_SIMULATOR_PASSWORD:-e2e-simulator-password}"
export MQTT_VIEWER_PASSWORD="${MQTT_VIEWER_PASSWORD:-e2e-viewer-password}"
export SIMULATOR_API_KEY="${SIMULATOR_API_KEY:-e2e-simulator-api-key}"
export BACKEND_PORT="${E2E_BACKEND_PORT:-18082}"
export FRONTEND_PORT="${E2E_FRONTEND_PORT:-13001}"
export POSTGRES_PORT="${E2E_POSTGRES_PORT:-15434}"
export MQTT_PORT="${E2E_MQTT_PORT:-11884}"

COMPOSE=(docker compose -p "$COMPOSE_PROJECT_NAME" -f compose.yaml)

cleanup() {
  local exit_code=$?
  trap - EXIT
  if [[ "$exit_code" -ne 0 ]]; then
    echo "Full-stack E2E failed; recent service logs follow." >&2
    "${COMPOSE[@]}" ps >&2 || true
    for service in backend frontend simulator; do
      echo "----- ${service} -----" >&2
      "${COMPOSE[@]}" logs --tail=120 "$service" >&2 || true
    done
  fi
  if [[ "${E2E_KEEP:-0}" != "1" ]]; then
    "${COMPOSE[@]}" down -v --remove-orphans >/dev/null 2>&1 || true
  else
    echo "Keeping full-stack E2E stack '$COMPOSE_PROJECT_NAME' running (E2E_KEEP=1)." >&2
  fi
  exit "$exit_code"
}
trap cleanup EXIT

echo "Resetting isolated full-stack E2E stack '$COMPOSE_PROJECT_NAME'..."
"${COMPOSE[@]}" down -v --remove-orphans >/dev/null 2>&1 || true

echo "Starting database, broker, backend, and frontend (NGINX)..."
"${COMPOSE[@]}" up -d --build database broker backend frontend

PROXY_URL="http://127.0.0.1:${FRONTEND_PORT}"
ready=false
for _ in $(seq 1 150); do
  status="$(curl -s -o /dev/null -w '%{http_code}' "${PROXY_URL}/api/auth/me" || true)"
  if [[ "$status" == "200" || "$status" == "401" ]]; then
    ready=true
    break
  fi
  sleep 2
done
if [[ "$ready" != "true" ]]; then
  echo "Backend did not become reachable through the NGINX proxy at ${PROXY_URL}" >&2
  exit 1
fi

echo "Seeding E2E municipality, hubs, vehicle type, vehicles, and users..."
"${COMPOSE[@]}" exec -T database psql -v ON_ERROR_STOP=1 \
  -U "$POSTGRES_USER" -d "$POSTGRES_DB" < e2e/seed.sql

vehicle_count="$("${COMPOSE[@]}" exec -T database psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -tAc \
  "SELECT count(*) FROM vehicle WHERE deleted = FALSE")"
vehicle_count="${vehicle_count//[[:space:]]/}"
if [[ -z "$vehicle_count" || "$vehicle_count" -lt 4 ]]; then
  echo "Unexpected fleet size after seeding: ${vehicle_count:-0}" >&2
  exit 1
fi

export VEHICLE_COUNT="$vehicle_count"
export PUBLISH_RATE=50
export FAULT_PROBABILITY=0
echo "Starting simulator for ${VEHICLE_COUNT} vehicles..."
"${COMPOSE[@]}" up -d --build --no-deps simulator

vehicles_ready=false
ready_count=0
for _ in $(seq 1 90); do
  ready_count="$("${COMPOSE[@]}" exec -T database psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -tAc \
    "SELECT count(*) FROM vehicle WHERE unique_serial LIKE 'E2E-BIKE-%' AND battery_percent >= 25 AND pending_maintenance = FALSE AND last_seen_at IS NOT NULL")"
  ready_count="${ready_count//[[:space:]]/}"
  if [[ "$ready_count" == "4" ]]; then
    vehicles_ready=true
    break
  fi
  sleep 1
done
if [[ "$vehicles_ready" != "true" ]]; then
  echo "E2E vehicles did not receive usable telemetry (ready: ${ready_count:-0}/4)" >&2
  exit 1
fi

if [[ ! -d e2e/node_modules ]]; then
  echo "Installing full-stack E2E test dependencies..."
  (cd e2e && npm ci --ignore-scripts)
fi

echo "Running full-stack Playwright suite against ${PROXY_URL}..."
cd "$ROOT_DIR/e2e"
E2E_BASE_URL="$PROXY_URL" \
  E2E_COMPOSE_PROJECT="$COMPOSE_PROJECT_NAME" \
  E2E_ROOT_DIR="$ROOT_DIR" \
  npx playwright test "$@"
