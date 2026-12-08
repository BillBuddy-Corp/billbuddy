# Nginx

Nginx sits in front of the backend and Keycloak in the Docker Compose deployment (`docker/docker-compose.prod.yml`). Kubernetes uses an Ingress instead (see [kubernetes.md](kubernetes.md)).

## What it does

- **TLS termination** on 443 (TLS 1.2/1.3); port 80 only redirects to HTTPS.
- **Routing:** `/api/` and `/actuator/health` go to the backend; Swagger UI is proxied; `/realms/billbuddy/` and `/resources/` go to Keycloak; every other path, including other actuator endpoints and Keycloak's `/admin`, returns 404.
- **Keycloak admin console:** published only on the host's loopback. Reach it with `ssh -L 8180:localhost:8180 <host>` and open `http://localhost:8180`. Its accounts are in the `master` realm, which Nginx does not publish either; `infra/keycloak/secure-master-realm.sh` runs after Keycloak starts, so that the console's own login also goes through the tunnel.
- **Rate limiting** per IP, returning `429`: SMS code endpoints (`/api/v1/users/me/mobile/`) 10 per minute with a burst of 5; Keycloak's login, signup and reset forms (`/realms/billbuddy/login-actions/`) 30 per minute with a burst of 20.
- **Security headers:** HSTS, `X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy`. Nginx is the single source; duplicates from the backend are hidden.
- **Uploads:** `client_max_body_size 6m` (receipts are capped at 5 MB by the backend), and a 90 s read timeout for receipt scans that call the Claude API.
- **Forwarded headers:** `X-Forwarded-For/Proto/Host`, which Spring honours (`server.forward-headers-strategy=framework`), so redirects and logs see the real client and scheme.

## Files

| Path | Contents |
|---|---|
| `nginx/nginx.conf` | Workers, logging (with request and upstream timings), gzip, rate-limit zones, upstreams with keep-alive. |
| `nginx/conf.d/api.conf` | The HTTP redirect server and the HTTPS server with routes. |
| `nginx/snippets/ssl.conf` | Certificate paths and TLS settings. |
| `nginx/snippets/headers.conf` | Security headers. |
| `nginx/snippets/proxy.conf` | Proxy headers, timeouts, keep-alive. |
| `nginx/snippets/keycloak.conf` | The proxy settings plus the larger buffers Keycloak needs. |
| `nginx/certs/` | `fullchain.pem` and `privkey.pem` (gitignored). |

Test a config change without restarting: `docker compose --env-file .env -f docker/docker-compose.yml -f docker/docker-compose.prod.yml exec nginx sh -c 'nginx -t && nginx -s reload'`.
