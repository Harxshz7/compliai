#!/usr/bin/env bash
# Waits until the web, api and ai /health endpoints answer with HTTP 200.
set -euo pipefail

root_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$root_dir"

# Load port overrides from infra/.env without clobbering anything already set.
if [ -f infra/.env ]; then
  set -a
  # shellcheck disable=SC1091
  . ./infra/.env
  set +a
fi

WEB_PORT="${WEB_PORT:-3000}"
API_PORT="${API_PORT:-8080}"
AI_PORT="${AI_PORT:-8000}"
TIMEOUT="${HEALTH_TIMEOUT:-240}"

deadline=$((SECONDS + TIMEOUT))

check() {
  local name="$1" url="$2"
  printf '  waiting for %-4s %s\n' "$name" "$url"
  while [ "$SECONDS" -lt "$deadline" ]; do
    if curl -fsS -o /dev/null --max-time 5 "$url"; then
      printf '  %-4s healthy\n' "$name"
      return 0
    fi
    sleep 3
  done
  printf '  %-4s did not become healthy within %ss\n' "$name" "$TIMEOUT" >&2
  return 1
}

echo "Waiting for services to become healthy (timeout ${TIMEOUT}s)..."
failed=0
check web "http://localhost:${WEB_PORT}/health" || failed=1
check api "http://localhost:${API_PORT}/health" || failed=1
check ai "http://localhost:${AI_PORT}/health" || failed=1

if [ "$failed" -ne 0 ]; then
  echo "" >&2
  echo "One or more services are not healthy. Inspect the logs with:" >&2
  echo "  docker compose -f infra/docker-compose.yml --env-file infra/.env logs --tail=100" >&2
  exit 1
fi

echo "All services are up:"
echo "  web  http://localhost:${WEB_PORT}  (health: /health)"
echo "  api  http://localhost:${API_PORT}  (health: /health)"
echo "  ai   http://localhost:${AI_PORT}   (health: /health, docs: /docs)"
