#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

PERF_PROFILE="${PERF_PROFILE:-real}"
if [[ "$PERF_PROFILE" != "preview" && "$PERF_PROFILE" != "real" \
  && "$PERF_PROFILE" != "stress" && "$PERF_PROFILE" != "soak" ]]; then
  echo "PERF_PROFILE must be 'preview', 'real', 'stress', or 'soak' (got '$PERF_PROFILE')" >&2
  exit 2
fi

export COMPOSE_PROJECT_NAME="${PERF_COMPOSE_PROJECT:-movingtrees-perf}"
export POSTGRES_DB="${POSTGRES_DB:-movingtrees}"
export POSTGRES_USER="${POSTGRES_USER:-movingtrees}"
export POSTGRES_PASSWORD="${POSTGRES_PASSWORD:-movingtrees}"
export MQTT_SIMULATOR_PASSWORD="${MQTT_SIMULATOR_PASSWORD:-perf-simulator-password}"
export MQTT_VIEWER_PASSWORD="${MQTT_VIEWER_PASSWORD:-perf-viewer-password}"
export SIMULATOR_API_KEY="${SIMULATOR_API_KEY:-perf-simulator-api-key}"
export BACKEND_PORT="${PERF_BACKEND_PORT:-18081}"
export FRONTEND_PORT="${PERF_FRONTEND_PORT:-13000}"
export POSTGRES_PORT="${PERF_POSTGRES_PORT:-15433}"
export MQTT_PORT="${PERF_MQTT_PORT:-11883}"

COMPOSE=(docker compose -p "$COMPOSE_PROJECT_NAME" -f compose.yaml -f performance/compose.performance.yaml)

cleanup() {
  if [[ "${PERF_KEEP:-0}" != "1" ]]; then
    "${COMPOSE[@]}" down -v --remove-orphans >/dev/null 2>&1 || true
  else
    echo "Keeping performance stack '$COMPOSE_PROJECT_NAME' running (PERF_KEEP=1)." >&2
  fi
}
trap cleanup EXIT

echo "Resetting isolated performance stack '$COMPOSE_PROJECT_NAME'..."
"${COMPOSE[@]}" down -v --remove-orphans >/dev/null 2>&1 || true

echo "Starting database, broker, backend, and frontend (NGINX)..."
"${COMPOSE[@]}" up -d --build database broker backend frontend

PROXY_URL="http://127.0.0.1:${FRONTEND_PORT}"
ready=false
for _ in $(seq 1 120); do
  status="$(curl -s -o /dev/null -w '%{http_code}' "${PROXY_URL}/api/auth/me" || true)"
  if [[ "$status" == "200" || "$status" == "401" ]]; then
    ready=true
    break
  fi
  sleep 2
done
if [[ "$ready" != "true" ]]; then
  echo "Backend did not become reachable through the NGINX proxy at ${PROXY_URL}" >&2
  "${COMPOSE[@]}" ps >&2 || true
  exit 1
fi

echo "Seeding performance municipality, workers, hub, and vehicles..."
"${COMPOSE[@]}" exec -T database psql -v ON_ERROR_STOP=1 \
  -U "$POSTGRES_USER" -d "$POSTGRES_DB" < performance/seed/seed.sql

echo "Publishing initial battery telemetry through MQTT..."
"${COMPOSE[@]}" run --rm --build --no-deps perf-seed-telemetry

vehicles_ready=false
for _ in $(seq 1 60); do
  counts="$("${COMPOSE[@]}" exec -T database psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -tAc \
    "SELECT count(*) || ':' || count(*) FILTER (WHERE battery_percent >= 50 AND status = 'AVAILABLE') FROM vehicle WHERE unique_serial LIKE 'PERF-%'")"
  total="${counts%%:*}"
  available="${counts##*:}"
  if [[ "$total" -gt 0 && "$available" -eq "$total" ]]; then
    vehicles_ready=true
    break
  fi
  sleep 1
done
if [[ "$vehicles_ready" != "true" ]]; then
  echo "Performance vehicles did not receive battery telemetry (total: ${total:-0}, ready: ${available:-0})" >&2
  exit 1
fi

mkdir -p performance/results
summary_file="performance/results/${PERF_PROFILE}-$(date -u +%Y%m%dT%H%M%SZ).json"

K6_BASE_URL="${PERF_BASE_URL:-http://frontend:8080}"
echo "Running k6 critical flow through NGINX (profile: ${PERF_PROFILE}, base URL: ${K6_BASE_URL})..."
set +e
"${COMPOSE[@]}" run --rm -T --user "$(id -u):$(id -g)" \
  k6 run -e SLO_PROFILE="$PERF_PROFILE" -e BASE_URL="$K6_BASE_URL" \
  --summary-export "/results/$(basename "$summary_file")" /scripts/critical-flow.js
k6_status=$?
set -e

echo "k6 summary saved to ${summary_file}"
exit "$k6_status"
