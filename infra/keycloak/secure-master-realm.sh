#!/bin/sh
# Runs once after Keycloak starts (Docker Compose production, and Kubernetes).
#
# The admin account lives in Keycloak's "master" realm, which the reverse proxy does not publish.
# This tells Keycloak that realm is reached on the loopback address (SSH tunnel or port-forward),
# so the admin console still works, and locks the admin account after repeated wrong passwords.
# The setting is stored in Keycloak's database, so running it again changes nothing.
set -u
kcadm=/opt/keycloak/bin/kcadm.sh
config=/tmp/kcadm.config

attempt=0
until "$kcadm" config credentials --config "$config" --server http://keycloak:8080 --realm master \
  --user "$KC_BOOTSTRAP_ADMIN_USERNAME" --password "$KC_BOOTSTRAP_ADMIN_PASSWORD" >/dev/null 2>&1; do
  attempt=$((attempt + 1))
  if [ "$attempt" -ge 60 ]; then
    echo "Could not sign in as the bootstrap admin, nothing changed (expected if you have replaced it)." >&2
    exit 1
  fi
  sleep 5
done

"$kcadm" update realms/master --config "$config" \
  -s attributes.frontendUrl=http://localhost:8180 -s bruteForceProtected=true &&
  echo "master realm: reached on localhost:8180 only, lockout on"
