# Architecture

BillBuddy is a mobile client talking to a single Spring Boot API backed by PostgreSQL.

```
React Native app (Expo, iOS/Android)
        │  1. sign in (Authorization Code + PKCE)    2. API calls with the access token
        ▼
Nginx (TLS, rate limiting, security headers)        or  Kubernetes Ingress
        │
        ├── /realms, /resources ──> Keycloak ──> its own PostgreSQL
        │                             └── SAML ──> a partner company's identity provider
        ▼
Spring Boot API (apps/backend, port 8080)  ── fetches Keycloak's public keys
   ├── PostgreSQL 15 (users, groups, expenses, settlements, ...)
   ├── Local upload volume (/app/uploads: receipts and attachments)
   ├── Anthropic Claude API (receipt scanning, structured tool use)
   └── Gmail SMTP (invite emails)
```

## Backend modules

`auth`, `admin`, `groups`, `friends`, `expenses`, `settlements`, `billscanner`, `notifications` and `storage`, each split into controller, service, repository, model and DTO packages. Feature docs live in [`apps/backend/docs`](../apps/backend/docs/README.md).

## Key design decisions

- **Keycloak signs users in; the API only validates tokens.** It is an OAuth 2.0 resource server with no passwords and no sessions, so any instance can serve any request. See [keycloak-migration.md](keycloak-migration.md).
- **AI extracts, Java calculates.** Claude only transcribes receipt lines; all money arithmetic is deterministic `BigDecimal` code, so itemized splits always reconcile to the receipt total.
- **Configuration through environment variables.** The same image runs locally, under Docker Compose and on Kubernetes; only env vars and secrets change.
- **Health endpoints for orchestration.** `/actuator/health/liveness` and `/actuator/health/readiness` (readiness includes the database) drive Kubernetes probes. The mail health check is off so an SMTP outage does not take the API out of service.

## Known limits and next steps

- **One backend instance.** Uploads live on a local volume (`LocalFileStorageService`). Running several replicas needs an object-storage implementation of `FileStorageService` (for example S3) first; the interface already exists.
- **Schema management.** Tables are created by Hibernate (`ddl-auto=update`). Versioned migrations (Flyway) are the right next step before real production data.
- **Single host on AWS.** Terraform provisions one EC2 host running Docker Compose. Postgres would move to RDS for managed backups and failover.
