# QuickBite infrastructure

## Container images

From the repository root, with Docker running in Linux-container mode:

```powershell
docker build -t quickbite-be:local .\quickbite-be
docker build -t quickbite-fe:local .\quickbite-fe
docker run --rm -p 8080:8080 quickbite-be:local
```

In another terminal, run `docker run --rm -p 8090:8080 quickbite-fe:local` and open `http://localhost:8090`. The local backend uses its default in-memory H2 database unless PostgreSQL datasource settings are supplied. Both images build from source; the backend build runs Maven verification, and the frontend build runs lint and excludes development routes.

The standalone frontend container does not proxy API traffic. Use the Vite development or preview proxy for local restaurant browsing, or put both containers behind a same-origin reverse proxy that routes the `/api` prefix to the backend.

The frontend is served by unprivileged NGINX, with SPA route fallback and cache rules for the service worker and versioned assets.

## GitHub Actions

- [CI](../.github/workflows/ci.yml) runs backend verification, frontend lint/build, desktop/mobile BDD tests, Docker builds, and Kubernetes manifest rendering on branch pushes and pull requests.
- [Release](../.github/workflows/release.yml) runs on new tags, repeats CI checks, publishes both images to GHCR, and creates a GitHub release with backend JAR and frontend archive assets.
- Images use `ghcr.io/talaatharb/food-delivery-app/quickbite-be:<tag>` and `ghcr.io/talaatharb/food-delivery-app/quickbite-fe:<tag>`. The repository name is part of each image path. Use Docker-compatible version tags such as `v0.0.1`; Docker metadata sanitizes other tag names. No moving `latest` tag is published.
- Publishing uses the repository's `GITHUB_TOKEN` with job-scoped package/release permissions. No registry credentials belong in source.

## Kubernetes prerequisites

- A Kubernetes cluster, `kubectl`, NGINX Ingress with class `nginx`, and cert-manager with an existing `letsencrypt-prod` ClusterIssuer.
- DNS records for `quickbite.talaatharb.net` and `quickbite-uaa.talaatharb.net` pointing to the ingress controller.
- A default StorageClass that provisions two 10Gi ReadWriteOnce volumes.
- Published GHCR images. Make the packages publicly readable or configure `imagePullSecrets` on the app Deployments using a separately created registry Secret.

The manifests are a single-replica starting point, not a high-availability production platform. PostgreSQL volumes persist across pod restarts. Configure backups, restore procedures, network policies, monitoring, and database least-privilege accounts before handling real customer data. The official PostgreSQL image's initialization user has superuser privileges; do not use that account for application traffic in a hardened deployment.

## Runtime configuration

Kustomize generates ConfigMaps from the non-secret files in [k8s/config](k8s/config):

| File | Settings |
| --- | --- |
| [quickbite-be.env](k8s/config/quickbite-be.env) | Backend datasource URL, readiness checks, API documentation flags, and sample-data loading (disabled) |
| [keycloak.env](k8s/config/keycloak.env) | Keycloak hostname, proxy, health, and database connection settings |
| [app-database.env](k8s/config/app-database.env) | Application database name and PostgreSQL data directory |
| [keycloak-database.env](k8s/config/keycloak-database.env) | Keycloak database name and PostgreSQL data directory |

Edit these files instead of putting runtime settings in Deployments or StatefulSets. Database usernames and passwords remain Secret references. Never add credentials to these tracked configuration files. Images, ports, probes, resources, and other Kubernetes workload settings remain in the manifests.

Generated ConfigMap names include a content hash. Applying the Kustomize bundle after changing configuration updates pod references and triggers a rollout. The Keycloak realm is also generated from [quickbite-realm.json](k8s/quickbite-realm.json) and mounted as a ConfigMap volume. **Do not apply individual workload YAML files with `kubectl apply -f`:** they reference ungenerated ConfigMap names and image placeholders. Apply the whole directory with `kubectl apply -k` instead. Keep datasource URLs aligned with the corresponding database names. PostgreSQL initialization settings only affect new data directories; changing a ConfigMap does not rename an existing database or migrate its data.

## Secrets and deployment

Create the namespace:

```powershell
kubectl apply -f .\infrastructure\k8s\namespace.yaml
```

Copy the [Secret example](secrets.example.yaml) to an ignored local file:

```powershell
Copy-Item .\infrastructure\secrets.example.yaml .\infrastructure\secrets.local.yaml
```

Replace every placeholder in `secrets.local.yaml` with your chosen usernames and independently generated passwords, then create the Secrets:

```powershell
kubectl apply -f .\infrastructure\secrets.local.yaml
```

The example contains no real credentials and is not included in the Kustomize bundle. Do not apply it unchanged or commit the populated local file. Kubernetes Secrets are not encrypted merely because they use `stringData`; protect access to them and configure cluster encryption at rest.

Alternatively, create three local environment files under `infrastructure` (ignored by Git):

| File | Required keys |
| --- | --- |
| `app-database.env` | `POSTGRES_USER=quickbite`, `POSTGRES_PASSWORD=<generated password>` |
| `keycloak-database.env` | `POSTGRES_USER=keycloak`, `POSTGRES_PASSWORD=<different generated password>` |
| `keycloak-admin.env` | `username=<bootstrap administrator>`, `password=<different generated password>` |

Do not use the placeholder strings as passwords. Protect these files and avoid committing them. Create the Secrets:

```powershell
kubectl -n quickbite create secret generic app-database --from-env-file=.\infrastructure\app-database.env
kubectl -n quickbite create secret generic keycloak-database --from-env-file=.\infrastructure\keycloak-database.env
kubectl -n quickbite create secret generic keycloak-admin --from-env-file=.\infrastructure\keycloak-admin.env
```

The [kustomization.yaml](k8s/kustomization.yaml) uses the published `v0.0.1` images. To deploy another release, set both `newTag` values to the same published version. Then render, inspect, and deploy:

```powershell
kubectl kustomize .\infrastructure\k8s
kubectl apply -k .\infrastructure\k8s
kubectl -n quickbite rollout status statefulset/postgres
kubectl -n quickbite rollout status statefulset/keycloak-postgres
kubectl -n quickbite rollout status deployment/keycloak
kubectl -n quickbite rollout status deployment/quickbite-be
kubectl -n quickbite rollout status deployment/quickbite-fe
kubectl -n quickbite get ingress,certificate,pvc
```

If individual YAML files were previously applied, reapply the complete bundle with `kubectl apply -k .\infrastructure\k8s` so the generated ConfigMaps and rewritten references are deployed together. If a pod still cannot start, inspect its events with `kubectl -n quickbite describe pod <pod-name>`: `FailedMount` can indicate a missing ConfigMap, while `ErrImagePull` or `ImagePullBackOff` can indicate an unavailable tag or insufficient registry permissions.

Do not delete PVCs as part of application updates. Changing a PostgreSQL initialization password Secret does not rotate an existing database password; rotate it in PostgreSQL and update the matching Secret together.

Existing database Secrets may still contain `POSTGRES_DB` from the earlier setup. That key is no longer read from Secrets; database names come from ConfigMaps. Secret updates do not automatically restart pods; restart the affected workloads after a coordinated credential rotation.

## Keycloak and authentication boundaries

Keycloak runs in production mode behind TLS-terminating ingress, with its own PostgreSQL instance. Its public URL is `https://quickbite-uaa.talaatharb.net`. Only the HTTP application port is exposed through its Service; management health endpoints remain internal. The ingress controller must overwrite forwarded headers correctly.

The imported `quickbite` realm has no demo users or embedded passwords. It defines `CUSTOMER`, `RESTAURANT_STAFF`, `DRIVER`, and `ADMIN` roles, a public `quickbite-web` client using authorization code flow with PKCE S256, and the `quickbite-api` access-token audience. Assign roles deliberately; registration and password grant flows are disabled.

- Issuer: `https://quickbite-uaa.talaatharb.net/realms/quickbite`
- Browser origin: `https://quickbite.talaatharb.net`
- Client ID: `quickbite-web`
- API audience: `quickbite-api`

Realm imports only create missing realms at startup; editing the JSON does not overwrite an existing realm. Update an existing realm through Keycloak's supported administration interfaces. Replace the temporary bootstrap administrator with a managed administrative account after initial setup.

**Provisioning Keycloak does not implement application login or API authorization.** The frontend currently has no OIDC integration and the backend has no resource-server configuration. Ingress routes every path under `/api` to the backend; other backend paths remain internal. Any endpoint added under `/api` is publicly reachable, so protected endpoints must enforce token validation and authorization before they are added. A future integration must validate issuer, audience, and role permissions server-side, and keep client credentials out of the browser.
