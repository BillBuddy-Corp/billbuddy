#!/usr/bin/env bash
# Build the backend image locally, optionally pushing it.
#   ci-cd/scripts/build-image.sh ghcr.io/billbuddy-corp/billbuddy-backend [tag] [--push]
# CI does the same with docker/build-push-action (see .github/workflows/deploy.yml).
set -euo pipefail
cd "$(dirname "$0")/../.."

image=${1:?usage: build-image.sh <image> [tag] [--push]}
tag=${2:-sha-$(git rev-parse --short=7 HEAD)}

docker build -t "$image:$tag" -t "$image:latest" apps/backend
echo "Built $image:$tag"

if [ "${3:-}" = "--push" ]; then
  docker push "$image:$tag"
  docker push "$image:latest"
fi
