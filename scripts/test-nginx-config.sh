#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

COMPOSE=(docker compose -f scripts/nginx-compose-test.yaml -p movingtrees-nginx-test)

cleanup() {
    "${COMPOSE[@]}" down -v --remove-orphans >/dev/null 2>&1 || true
}
trap cleanup EXIT

"${COMPOSE[@]}" up -d --force-recreate

PORT=""
for _ in $(seq 1 60); do
    PORT="$("${COMPOSE[@]}" port frontend 8080 2>/dev/null | awk -F: 'NF { print $NF }' | head -n1 || true)"
    if [[ -n "$PORT" ]] && curl -sf "http://127.0.0.1:${PORT}/api/fleet/summary" >/dev/null 2>&1; then
        break
    fi
    sleep 0.5
done

if [[ -z "$PORT" ]]; then
    echo "NGINX test container did not start" >&2
    exit 1
fi

SUMMARY="$(curl -sf "http://127.0.0.1:${PORT}/api/fleet/summary")"
if ! grep -q '"path": "/fleet/summary"' <<<"$SUMMARY"; then
    echo "Generic /api proxy did not strip the prefix: $SUMMARY" >&2
    exit 1
fi

FIRST_CHUNK="$(curl -sN --max-time 2 "http://127.0.0.1:${PORT}/api/fleet/live/stream" || true)"
if ! grep -q 'id: 1' <<<"$FIRST_CHUNK"; then
    echo "SSE response was buffered or did not stream promptly: $FIRST_CHUNK" >&2
    exit 1
fi
if ! grep -q 'data: path=/fleet/live/stream' <<<"$FIRST_CHUNK"; then
    echo "SSE proxy did not strip the /api prefix: $FIRST_CHUNK" >&2
    exit 1
fi

FULL_STREAM="$(curl -sN --max-time 8 "http://127.0.0.1:${PORT}/api/fleet/live/stream" || true)"
if ! grep -q 'id: 1' <<<"$FULL_STREAM" || ! grep -q 'id: 2' <<<"$FULL_STREAM"; then
    echo "SSE stream did not deliver all events: $FULL_STREAM" >&2
    exit 1
fi

echo "NGINX /api proxy and SSE streaming configuration verified"
