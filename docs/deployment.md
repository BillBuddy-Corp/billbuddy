# Deployment

The production path is: **GitHub Actions** builds and tests every change, pushes an image to **GitHub Container Registry**, and deploys it to an **AWS EC2** host (provisioned with **Terraform**) running **Docker Compose behind Nginx**. The same image also runs on **Kubernetes** (see [kubernetes.md](kubernetes.md)).

## 1. CI (`.github/workflows/ci.yml`)

Runs on every pull request and push to `main`:

| Job | Checks |
|---|---|
| Backend tests | `./mvnw verify`: all JUnit/Mockito unit and integration tests |
| Frontend type check | `npm ci` and `tsc --noEmit` for the React Native app |
| Docker image builds | Builds the backend image with layer caching |
| Kubernetes manifests render | `kubectl kustomize` for every overlay |
| Terraform validate | `fmt -check`, `init -backend=false`, `validate` |

## 2. CD (`.github/workflows/deploy.yml`)

Triggered only after CI succeeds on `main`, or manually:

1. Builds and pushes `ghcr.io/<owner>/billbuddy-backend:sha-<commit>` (plus `latest`).
2. Copies `docker/`, `nginx/` (without certs), `infra/keycloak/realms/` and `ci-cd/scripts/deploy.sh` to `/opt/billbuddy` on the host over SSH.
3. Runs `deploy.sh`: pulls the image, `docker compose up -d`, then waits for the API health check and Keycloak's discovery document. If either never answers, the job fails and prints the backend and Keycloak logs.

**Rollback:** run the Deploy workflow manually with `image_tag` set to a previous `sha-...` tag. That image is redeployed without a rebuild.

The deploy job uses a protected `production` environment, so it can require manual approval. It is skipped until the repository variable `DEPLOY_HOST` is set.

**Repository settings needed:**

| Name | Type | Value |
|---|---|---|
| `DEPLOY_HOST` | variable | the Elastic IP or DNS name from Terraform |
| `DEPLOY_SSH_KEY` | secret | private key matching `ssh_public_key` in Terraform |

## 3. Infrastructure (`infra/terraform`)

Provisions a VPC with a public subnet, an internet gateway and routing, a security group (80/443 open, SSH only from `admin_cidr`, which may not be `0.0.0.0/0`), an Ubuntu 24.04 EC2 instance with an encrypted gp3 disk and IMDSv2 enforced, and an Elastic IP. On first boot, `infra/cloud-init/docker-install.sh` installs Docker Engine and the Compose plugin from Docker's official repository.

```bash
cd infra/terraform
cp terraform.tfvars.example terraform.tfvars   # set ssh_public_key and admin_cidr
terraform init
terraform plan
terraform apply
```

## 4. One-time host setup

After `terraform apply`, an admin places the secrets that never go through CI:

```bash
scp .env ubuntu@<public_ip>:/opt/billbuddy/.env     # includes KEYCLOAK_PUBLIC_URL and the Keycloak passwords
scp fullchain.pem privkey.pem ubuntu@<public_ip>:/opt/billbuddy/nginx/certs/
```

## Verified locally

- Compose prod stack behind Nginx with TLS: all `scripts/auth_check.py` checks, 404 for `/admin`, the `master` realm and private actuator paths, the admin console working on the loopback port, rate limiting (429 after the burst), single security headers.
- Kubernetes (kind): all `scripts/auth_check.py` checks with Keycloak in production mode. At first start the apps restart until their databases are reachable.
- Both overlays render, Terraform is unchanged, workflows pass `actionlint`, and all 422 backend tests pass.
- Not repeated since Keycloak was added: the deploy script on a fresh host, and data surviving pod restarts.
