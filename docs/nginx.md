# Nginx

Nginx sits in front of the backend in the Docker Compose deployment (`docker/docker-compose.prod.yml`). Kubernetes uses an Ingress instead (see [kubernetes.md](kubernetes.md)).

## What it does

- **TLS termination** on 443 (TLS 1.2/1.3); port 80 only redirects to HTTPS.
- **Routing:** `/api/` and `/actuator/health` go to the backend; Swagger UI is proxied; every other path, including other actuator endpoints, returns 404.
- **Rate limiting:** `/api/v1/auth/` (login, signup, password reset) is limited to 10 requests per minute per IP with a burst of 5, returning `429`.
- **Security headers:** HSTS, `X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy`. Nginx is the single source; duplicates from the backend are hidden.
- **Uploads:** `client_max_body_size 6m` (receipts are capped at 5 MB by the backend), and a 90 s read timeout for receipt scans that call the Claude API.
- **Forwarded headers:** `X-Forwarded-For/Proto/Host`, which Spring honours (`server.forward-headers-strategy=framework`), so redirects and logs see the real client and scheme.

## Files

| Path | Contents |
|---|---|
| `nginx/nginx.conf` | Workers, logging (with request and upstream timings), gzip, rate-limit zone, upstream with keep-alive. |
| `nginx/conf.d/api.conf` | The HTTP redirect server and the HTTPS server with routes. |
| `nginx/snippets/ssl.conf` | Certificate paths and TLS settings. |
| `nginx/snippets/headers.conf` | Security headers. |
| `nginx/snippets/proxy.conf` | Proxy headers, timeouts, keep-alive. |
| `nginx/certs/` | `fullchain.pem` and `privkey.pem` (gitignored). |

Test a config change without restarting: `docker exec billbuddy-nginx nginx -t && docker exec billbuddy-nginx nginx -s reload`.
