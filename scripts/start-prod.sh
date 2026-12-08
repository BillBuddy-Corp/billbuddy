#!/usr/bin/env bash
# Production-style stack: backend and Keycloak (each with Postgres) behind Nginx (HTTPS on 443).
# Set BACKEND_IMAGE to run a prebuilt image instead of building locally.
set -euo pipefail
cd "$(dirname "$0")/.."

if [ ! -f .env ]; then
  echo "Missing .env. Run: cp .env.example .env and fill in the values." >&2
  exit 1
fi
if [ ! -f nginx/certs/fullchain.pem ] || [ ! -f nginx/certs/privkey.pem ]; then
  echo "Missing TLS certificate in nginx/certs. For local testing run scripts/gen-dev-certs.sh." >&2
  exit 1
fi

compose=(docker compose --env-file .env -f docker/docker-compose.yml -f docker/docker-compose.prod.yml)
if [ -n "${BACKEND_IMAGE:-}" ]; then
  "${compose[@]}" pull backend
  "${compose[@]}" up -d --no-build "$@"
else
  "${compose[@]}" up -d --build "$@"
fi
echo "API: https://localhost/api/v1  (health: https://localhost/actuator/health)"
