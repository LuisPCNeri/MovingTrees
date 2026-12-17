#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

if [[ ! -f .env ]]; then
  echo "Missing .env. Copy .env.example to .env and replace the placeholder secrets first." >&2
  exit 1
fi

COMPOSE=(docker compose -f compose.yaml -f observability/compose.observability.yaml)

echo "Starting MovingTrees with Prometheus, Alertmanager and Grafana..."
"${COMPOSE[@]}" up -d --build "$@"

cat <<'EOF'
Observability endpoints:
  Grafana:      http://localhost:${GRAFANA_PORT:-3001} (admin / ${GRAFANA_ADMIN_PASSWORD:-movingtrees})
  Prometheus:   http://localhost:${PROMETHEUS_PORT:-9090}
  Alertmanager: http://localhost:${ALERTMANAGER_PORT:-9093}
  Alert sink:   http://localhost:${ALERT_RECEIVER_PORT:-5001}/alerts
EOF
