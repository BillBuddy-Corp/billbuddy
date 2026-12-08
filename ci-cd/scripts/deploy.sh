#!/usr/bin/env bash
# Runs ON the app host (copied there by the Deploy workflow).
#   BACKEND_IMAGE=ghcr.io/billbuddy-corp/billbuddy-backend:sha-1a2b3c4 bash deploy.sh
# Expects /opt/billbuddy/.env and nginx/certs/{fullchain,privkey}.pem placed by an admin.
set -euo pipefail

app_dir=${APP_DIR:-/opt/billbuddy}
: "${BACKEND_IMAGE:?set BACKEND_IMAGE to the image to deploy}"
export BACKEND_IMAGE
cd "$app_dir"

[ -f .env ] || { echo "Missing $app_dir/.env" >&2; exit 1; }
[ -f nginx/certs/fullchain.pem ] || { echo "Missing TLS certificate in $app_dir/nginx/certs" >&2; exit 1; }

compose=(docker compose --env-file .env -f docker/docker-compose.yml -f docker/docker-compose.prod.yml)
"${compose[@]}" pull backend
"${compose[@]}" up -d --no-build --remove-orphans

for _ in $(seq 1 30); do
  if curl -fsk https://localhost/actuator/health > /dev/null &&
    curl -fsk https://localhost/realms/billbuddy/.well-known/openid-configuration > /dev/null; then
    echo "Deployed $BACKEND_IMAGE"
    docker image prune -f > /dev/null
    exit 0
  fi
  sleep 5
done

echo "Health check failed after deploying $BACKEND_IMAGE" >&2
"${compose[@]}" logs --tail=100 backend keycloak >&2
exit 1
