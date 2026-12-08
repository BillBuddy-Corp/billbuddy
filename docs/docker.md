# Docker

## Images

`apps/backend/Dockerfile` is a two-stage build:

1. **Builder** (`maven` + Temurin 17): resolves dependencies in a cached layer, then packages the jar.
2. **Runtime** (`eclipse-temurin:17-jre`): runs as an unprivileged user (uid 10001), owns only `/app/uploads`, and sizes the heap from the container memory limit (`-XX:MaxRAMPercentage=75`).

## Compose files

| File | Purpose |
|---|---|
| `docker/docker-compose.yml` | Base: Postgres 15 + backend, named volumes for data and uploads. |
| `docker/docker-compose.dev.yml` | Dev profile (Hibernate `ddl-auto=update`, SQL logging); API exposed on `localhost:8080`. |
| `docker/docker-compose.prod.yml` | Adds Nginx on 80/443, hides the backend port, restarts on failure, and can run a prebuilt image via `BACKEND_IMAGE`. |

## Running

```bash
cp .env.example .env          # fill in real values
scripts/start-dev.sh          # http://localhost:8080
```

Production-style, behind Nginx with HTTPS:

```bash
scripts/gen-dev-certs.sh      # self-signed cert, local testing only
scripts/start-prod.sh         # https://localhost
BACKEND_IMAGE=ghcr.io/billbuddy-corp/billbuddy-backend:sha-1a2b3c4 scripts/start-prod.sh   # prebuilt image
```

Secrets stay in `.env` (gitignored); `.env.example` lists every variable.
