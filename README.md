# BillBuddy

A Splitwise-style expense-splitting app with AI-powered receipt scanning: photograph a bill and it's automatically broken down into itemized shares, ready to split with a group.

**Status: in active development.**

## Screenshots

<table>
  <tr>
    <td><img src="docs/screenshots/groups-list.png" width="260" alt="Groups list"></td>
    <td><img src="docs/screenshots/bill-scanner.png" width="260" alt="Bill scanner itemized split"></td>
    <td><img src="docs/screenshots/group-detail.png" width="260" alt="Group detail with expenses"></td>
  </tr>
  <tr>
    <td align="center">Groups overview</td>
    <td align="center">AI receipt scan &rarr; itemized split</td>
    <td align="center">Group expense feed</td>
  </tr>
</table>

## How the bill scanner works

Photograph a receipt and Claude's vision API reads it via structured tool-use: merchant, per-item price, quantity, and any discounts. Claude only transcribes what's printed — it never does arithmetic. All the math (netting per-item discounts into prices, merging duplicate lines, scaling items to sum exactly to the receipt total) runs deterministically in the backend, so the itemized split is always guaranteed to reconcile to the amount actually charged. See [`apps/backend/docs/bill-scanner.md`](apps/backend/docs/bill-scanner.md) for the full design.

## Tech stack

**Backend**: Java, Spring Boot, Spring Security (OAuth 2.0 resource server), Keycloak (OpenID Connect, PKCE), Spring Data JPA, PostgreSQL, Claude API (Anthropic), Maven, JUnit/Mockito

**Frontend**: TypeScript, React Native (Expo), React Navigation, Zustand, Axios, NativeWind/Tailwind

**Infrastructure**: Docker and Docker Compose, Nginx (TLS, rate limiting), Kubernetes with Kustomize (dev and prod overlays), Terraform on AWS (VPC, EC2, Elastic IP), GitHub Actions CI/CD with GitHub Container Registry

## Features

- Sign-in through Keycloak: Authorization Code with PKCE, email verification, password reset, admin role
- Groups and friends, with email and shareable-link invites (deep-linked into the app)
- Four expense-split types: equal, exact, percentage, and itemized-by-receipt-line
- Multi-currency expenses with live FX-rate lookups
- AI receipt scanning (see above) with a full-screen receipt viewer
- Balances, settlements, and recurring expenses

## Documentation

Backend feature docs (endpoint reference, error codes, design notes):

- [Backend overview](apps/backend/docs/README.md)
- [Authentication and authorization](apps/backend/docs/auth.md)
- [Bill Scanner](apps/backend/docs/bill-scanner.md)
- [Expenses](apps/backend/docs/expenses.md)
- [Friends](apps/backend/docs/friends.md)
- [Groups](apps/backend/docs/groups.md)
- [Notifications](apps/backend/docs/notifications.md)
- [Recurring expenses](apps/backend/docs/recurring-expenses.md)
- [Settlements](apps/backend/docs/settlements.md)
- [Storage](apps/backend/docs/storage.md)

Frontend conventions: [`apps/frontend/docs/frontend-architecture.md`](apps/frontend/docs/frontend-architecture.md)

## Running it locally

```bash
cp .env.example .env   # fill in the placeholder values
scripts/start-dev.sh
```

The API comes up on `http://localhost:8080` (Swagger UI at `/swagger-ui.html`) and Keycloak on `http://localhost:8180`. Check sign-in and permissions with `python3 scripts/auth_check.py`. Then, from `apps/frontend`:

```bash
npm install
npx expo run:ios      # or: npx expo run:android
```

Quicker on the iOS simulator, using Expo Go: `npx expo start --localhost --ios`. The `--localhost` matters, because Keycloak only accepts sign-in redirects to that address.

## Deployment

Every pull request runs CI (backend tests, frontend type check, Docker build, Kubernetes render, Terraform validate). Merges to `main` build an image, push it to GitHub Container Registry and deploy it to an AWS host provisioned with Terraform, running Docker Compose behind Nginx. The same image runs on Kubernetes through the Kustomize overlays.

- [Architecture](docs/architecture.md)
- [Move to Keycloak: before and after](docs/keycloak-migration.md)
- [Deployment and CI/CD](docs/deployment.md)
- [Docker](docs/docker.md)
- [Nginx](docs/nginx.md)
- [Kubernetes](docs/kubernetes.md)
