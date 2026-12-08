# TLS certificates

Nginx expects `fullchain.pem` and `privkey.pem` in this folder. They are gitignored and never committed.

- Local testing: run `scripts/gen-dev-certs.sh` to create a self-signed pair.
- Production: copy in a real certificate (for example from Let's Encrypt via certbot) before starting the stack.
