#!/usr/bin/env bash
# Self-signed certificate for local HTTPS testing only. Never use it in production.
set -euo pipefail
cd "$(dirname "$0")/../nginx/certs"

openssl req -x509 -nodes -newkey rsa:2048 -days 30 \
  -keyout privkey.pem -out fullchain.pem \
  -subj "/CN=localhost" \
  -addext "subjectAltName=DNS:localhost,IP:127.0.0.1"
echo "Wrote nginx/certs/fullchain.pem and privkey.pem (valid 30 days)."
