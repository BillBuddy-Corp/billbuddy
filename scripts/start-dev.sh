#!/usr/bin/env bash
# Local development: Postgres + backend (dev profile) with the API on http://localhost:8080.
set -euo pipefail
cd "$(dirname "$0")/.."

if [ ! -f .env ]; then
  echo "Missing .env. Run: cp .env.example .env and fill in the values." >&2
  exit 1
fi

docker compose -f docker/docker-compose.yml -f docker/docker-compose.dev.yml up -d --build "$@"
echo "Backend: http://localhost:8080  (Swagger UI: http://localhost:8080/swagger-ui.html)"
