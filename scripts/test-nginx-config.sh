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

BASE_URL="http://127.0.0.1:${PORT}"

assert_security_headers() {
    local url="$1"
    local headers
    headers="$(curl -sS -D - -o /dev/null "$url")"
    for header_and_value in \
        "Strict-Transport-Security:max-age=31536000" \
        "X-Content-Type-Options:nosniff" \
        "X-Frame-Options:DENY"; do
        local header="${header_and_value%%:*}"
        local value="${header_and_value#*:}"
        if ! grep -Eiq "^${header}:[[:space:]]*${value}([;[:space:]]|$)" <<<"$headers"; then
            echo "Missing or incorrect ${header} header on ${url}: ${headers}" >&2
            exit 1
        fi
    done
}

UI="$(curl -sf "${BASE_URL}/")"
if ! grep -q 'MovingTrees NGINX proxy test' <<<"$UI"; then
    echo "NGINX did not serve the UI test page: $UI" >&2
    exit 1
fi
assert_security_headers "${BASE_URL}/"

SUMMARY="$(curl -sf "http://127.0.0.1:${PORT}/api/fleet/summary")"
if ! grep -q '"ok": true' <<<"$SUMMARY"; then
    echo "Generic /api proxy did not reach the upstream: $SUMMARY" >&2
    exit 1
fi

AUTHORIZATION="$(curl -sf \
    -H 'Authorization: Bearer compose-test-token' \
    "${BASE_URL}/api/auth/header-check")"
if ! grep -q '"authorization":"Bearer compose-test-token"' <<<"$AUTHORIZATION"; then
    echo "Authorization header was not forwarded to the API: $AUTHORIZATION" >&2
    exit 1
fi

UNAUTHENTICATED="$(curl -sS -i "${BASE_URL}/api/auth/me")"
if ! grep -Eq '^HTTP/[0-9.]+ 401' <<<"$UNAUTHENTICATED"; then
    echo "Unauthenticated API request did not return 401: $UNAUTHENTICATED" >&2
    exit 1
fi
if ! grep -q '"message":"Authentication required"' <<<"$UNAUTHENTICATED"; then
    echo "Unauthenticated API response did not come from the API: $UNAUTHENTICATED" >&2
    exit 1
fi
assert_security_headers "${BASE_URL}/api/auth/me"

FIRST_CHUNK="$(curl -sN --max-time 2 "http://127.0.0.1:${PORT}/api/fleet/live/stream" || true)"
if ! grep -q 'id: 1' <<<"$FIRST_CHUNK"; then
    echo "SSE response was buffered or did not stream promptly: $FIRST_CHUNK" >&2
    exit 1
fi
if ! grep -q 'data: ok' <<<"$FIRST_CHUNK"; then
    echo "SSE proxy did not reach the upstream: $FIRST_CHUNK" >&2
    exit 1
fi

FULL_STREAM="$(curl -sN --max-time 8 "http://127.0.0.1:${PORT}/api/fleet/live/stream" || true)"
if ! grep -q 'id: 1' <<<"$FULL_STREAM" || ! grep -q 'id: 2' <<<"$FULL_STREAM"; then
    echo "SSE stream did not deliver all events: $FULL_STREAM" >&2
    exit 1
fi

echo "NGINX proxy, authorization forwarding, security headers, unauthenticated response, and SSE streaming verified"
