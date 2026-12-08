# Kubernetes

Manifests use Kustomize: a shared base, an ingress layer, and one overlay per environment.

```
k8s/
├── base/            backend Deployment + Service, uploads PVC, Postgres StatefulSet + headless Service, ConfigMap
├── ingress/         Ingress routing /api and /actuator/health to the backend
└── overlays/
    ├── dev/         local cluster: namespace billbuddy-dev, dev profile, host billbuddy.localhost
    └── prod/        namespace billbuddy, GHCR image, TLS via cert-manager, larger resources and DB volume
```

## Highlights

- **Probes:** startup and liveness use `/actuator/health/liveness`; readiness uses `/actuator/health/readiness`, which includes the database, so a pod only gets traffic when it can reach Postgres.
- **Hardening:** non-root (uid 10001), read-only root filesystem (writable `/tmp` and uploads only), all Linux capabilities dropped, no privilege escalation, `RuntimeDefault` seccomp.
- **Config vs secrets:** non-secret settings come from a generated ConfigMap; secrets from a `secretGenerator` reading each overlay's gitignored `secrets.env`. Generated names carry a content hash, so changing a value rolls the pods automatically.
- **Postgres** runs as a StatefulSet with a persistent volume claim template (5 Gi dev, 20 Gi prod).
- **One backend replica with `Recreate`:** uploads are on a ReadWriteOnce volume, so only one pod can mount it. See the scaling note in [architecture.md](architecture.md).
- **Ingress** targets an NGINX ingress controller (`ingressClassName: nginx`); prod adds TLS with a cert-manager `ClusterIssuer`.

## Run it locally with kind

```bash
kind create cluster --name billbuddy
docker build -t billbuddy-backend:dev apps/backend
kind load docker-image billbuddy-backend:dev --name billbuddy
cp k8s/overlays/dev/secrets.env.example k8s/overlays/dev/secrets.env   # fill in values
kubectl apply -k k8s/overlays/dev
kubectl -n billbuddy-dev rollout status deployment/backend
kubectl -n billbuddy-dev port-forward svc/backend 8080:80
curl http://localhost:8080/actuator/health
```

Preview what an overlay produces without a cluster: `kubectl kustomize k8s/overlays/prod`.

## Production

CI pushes images to `ghcr.io/billbuddy-corp/billbuddy-backend`. To deploy a specific build:

```bash
cd k8s/overlays/prod
kustomize edit set image billbuddy-backend=ghcr.io/billbuddy-corp/billbuddy-backend:sha-1a2b3c4
kubectl apply -k .
```
