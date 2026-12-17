#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

TRIVY_IMAGE="${TRIVY_IMAGE:-aquasec/trivy:0.77.0@sha256:6c905f47039ccead7e05e9c452b9a880e02d5a410d7eb6b70fa71fd9f7f54a36}"
TRIVY_SEVERITY="${TRIVY_SEVERITY:-HIGH,CRITICAL}"
REPORT_DIR="${TRIVY_REPORT_DIR:-reports/trivy}"
TRIVY_CACHE_VOLUME="${TRIVY_CACHE_VOLUME:-movingtrees-trivy-cache}"
IMAGE_PREFIX="${TRIVY_IMAGE_PREFIX:-movingtrees-scan}"

if ! docker info >/dev/null 2>&1; then
  echo "Docker is required to build and scan container images." >&2
  exit 1
fi

if [[ $# -eq 0 ]]; then
  targets=(backend frontend simulator)
else
  targets=("$@")
fi

for target in "${targets[@]}"; do
  case "$target" in
    backend|frontend|simulator) ;;
    *)
      echo "Unknown image target: ${target}. Use backend, frontend, or simulator." >&2
      exit 2
      ;;
  esac
done

mkdir -p "$REPORT_DIR"
docker volume create "$TRIVY_CACHE_VOLUME" >/dev/null

scan_image() {
  local name="$1"
  local context="$2"
  local dockerfile="$3"
  local tag="${IMAGE_PREFIX}-${name}:local"
  local status=0

  echo "==> Building ${tag} from ${context}/${dockerfile}"
  if ! docker build -t "$tag" -f "${context}/${dockerfile}" "$context"; then
    echo "Failed to build ${tag}." >&2
    return 2
  fi

  echo "==> Scanning ${tag} for ${TRIVY_SEVERITY} vulnerabilities"
  if docker run --rm \
    -v /var/run/docker.sock:/var/run/docker.sock \
    -v "${TRIVY_CACHE_VOLUME}:/root/.cache/trivy" \
    "$TRIVY_IMAGE" image \
    --scanners vuln \
    --severity "$TRIVY_SEVERITY" \
    --ignore-unfixed \
    --exit-code 1 \
    --no-progress \
    "$tag" | tee "${REPORT_DIR}/${name}.txt"; then
    return 0
  else
    status=$?
  fi

  echo "Trivy reported blocking findings for ${tag} (exit ${status})." >&2
  return 1
}

scan_target() {
  case "$1" in
    backend)
      scan_image backend backend Dockerfile
      ;;
    frontend)
      scan_image frontend frontend Dockerfile
      ;;
    simulator)
      scan_image simulator . Dockerfile
      ;;
  esac
}

failed=0
for target in "${targets[@]}"; do
  if scan_target "$target"; then
    continue
  else
    status=$?
  fi

  if [[ "$status" -eq 2 ]]; then
    exit 2
  fi
  failed=1
done

if [[ "$failed" -ne 0 ]]; then
  echo "One or more container image scans found vulnerabilities. See ${REPORT_DIR}/." >&2
  exit 1
fi

echo "All container image scans passed. Reports are in ${REPORT_DIR}/."
