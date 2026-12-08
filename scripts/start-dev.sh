#!/usr/bin/env bash
# Local development: Postgres, Keycloak, Mailpit and the backend (dev profile).
set -euo pipefail
cd "$(dirname "$0")/.."

if [ ! -f .env ]; then
  echo "Missing .env. Run: cp .env.example .env and fill in the values." >&2
  exit 1
fi

docker compose --env-file .env -f docker/docker-compose.yml -f docker/docker-compose.dev.yml up -d --build "$@"
echo "Backend:  http://localhost:8080  (Swagger UI: http://localhost:8080/swagger-ui.html)"
echo "Keycloak: http://localhost:8180  (admin console)   Mail inbox: http://localhost:8025"
