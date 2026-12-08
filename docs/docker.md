# Docker

## Images

`apps/backend/Dockerfile` is a two-stage build:

1. **Builder** (`maven` + Temurin 17): resolves dependencies in a cached layer, then packages the jar.
2. **Runtime** (`eclipse-temurin:17-jre`): runs as an unprivileged user (uid 10001), owns only `/app/uploads`, and sizes the heap from the container memory limit (`-XX:MaxRAMPercentage=75`).

## Compose files

| File | Purpose |
|---|---|
| `docker/docker-compose.yml` | Base: Postgres 15, backend and Keycloak (realms imported from `infra/keycloak/realms`). |
| `docker/docker-compose.dev.yml` | Dev profile; Keycloak in dev mode on `localhost:8180` and Mailpit (mail catcher) on `localhost:8025`. |
| `docker/docker-compose.prod.yml` | Adds Nginx on 80/443 and Keycloak's own Postgres, runs Keycloak in production mode, hides the backend port, and can run a prebuilt image via `BACKEND_IMAGE`. |

## Running

```bash
cp .env.example .env          # fill in real values
scripts/start-dev.sh          # API http://localhost:8080, Keycloak http://localhost:8180
python3 scripts/auth_check.py # end-to-end sign-in and permission checks
```

Production-style, behind Nginx with HTTPS. First set `KEYCLOAK_PUBLIC_URL=https://localhost`, `KC_BOOTSTRAP_ADMIN_PASSWORD` and `KC_DB_PASSWORD` in `.env`:

```bash
scripts/gen-dev-certs.sh      # self-signed cert, local testing only
scripts/start-prod.sh         # https://localhost
BACKEND_IMAGE=ghcr.io/billbuddy-corp/billbuddy-backend:sha-1a2b3c4 scripts/start-prod.sh   # prebuilt image
```

Secrets stay in `.env` (gitignored); `.env.example` lists every variable.
