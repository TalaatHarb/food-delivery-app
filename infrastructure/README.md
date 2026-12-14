# QuickBite infrastructure

For development without Kubernetes, PostgreSQL, or a local Keycloak, see the
[local sample-data setup](local/README.md).

## Container images

From the repository root, with Docker running in Linux-container mode:

```powershell
docker build -t quickbite-be:local .\quickbite-be
docker build -t quickbite-fe:local .\quickbite-fe
docker run --rm -e QUICKBITE_POPULATE_TEST_DATA=false -p 8080:8080 quickbite-be:local
```

In another terminal, run `docker run --rm -p 8090:8080 quickbite-fe:local` and open `http://localhost:8090`. This backend example disables sample seeding, which otherwise requires configured object storage. The local backend uses its default in-memory H2 database unless PostgreSQL datasource settings are supplied. Both images build from source; the backend build runs Maven verification, and the frontend build runs lint and excludes development routes.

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
- A default StorageClass that provisions three 10Gi ReadWriteOnce volumes (two databases and the object store), or separately provisioned matching PVs.
- Published GHCR images. Make the packages publicly readable or configure `imagePullSecrets` on the app Deployments using a separately created registry Secret.

The manifests are a single-replica starting point, not a high-availability production platform. PostgreSQL and object-store volumes persist across pod restarts. Configure backups, restore procedures, monitoring, network policies, and database least-privilege accounts before handling real customer data. The official PostgreSQL image's initialization user has superuser privileges; do not use that account for application traffic in a hardened deployment.

## Runtime configuration

Kustomize generates ConfigMaps from the non-secret files in [k8s/config](k8s/config):

| File | Settings |
| --- | --- |
| [quickbite-be.env](k8s/config/quickbite-be.env) | Backend datasource and object-store URLs, bucket name, readiness checks, API documentation flags, and sample-data loading |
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

Replace every placeholder in `secrets.local.yaml` with your chosen usernames and independently generated passwords. In `object-store`, the reader and sample-writer access and secret keys must match their corresponding values inside `config.json`; use distinct credentials for the administrator, reader, and sample writer. The JSON must remain valid. Then create the Secrets:

```powershell
kubectl apply -f .\infrastructure\secrets.local.yaml
```

The example contains no real credentials and is not included in the Kustomize bundle. Do not apply it unchanged or commit the populated local file. Kubernetes Secrets are not encrypted merely because they use `stringData`; protect access to them and configure cluster encryption at rest.

Alternatively, create three local environment files under `infrastructure` (ignored by Git), and apply the `object-store` Secret from the populated example separately:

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
kubectl -n quickbite rollout status statefulset/object-store
kubectl -n quickbite rollout status deployment/keycloak
kubectl -n quickbite rollout status deployment/quickbite-be
kubectl -n quickbite rollout status deployment/quickbite-fe
kubectl -n quickbite get ingress,certificate,pvc
```

If individual YAML files were previously applied, reapply the complete bundle with `kubectl apply -k .\infrastructure\k8s` so the generated ConfigMaps and rewritten references are deployed together. If a pod still cannot start, inspect its events with `kubectl -n quickbite describe pod <pod-name>`: `FailedMount` can indicate a missing ConfigMap, while `ErrImagePull` or `ImagePullBackOff` can indicate an unavailable tag or insufficient registry permissions.

Do not delete PVCs as part of application updates. Changing a PostgreSQL initialization password Secret does not rotate an existing database password; rotate it in PostgreSQL and update the matching Secret together.

Existing database Secrets may still contain `POSTGRES_DB` from the earlier setup. That key is no longer read from Secrets; database names come from ConfigMaps. Secret updates do not automatically restart pods; restart the affected workloads after a coordinated credential rotation.

## Object storage and images

The single-node SeaweedFS `object-store` StatefulSet exposes a private S3-compatible Service and requests a 10Gi PVC, `data-object-store-0`. With a default dynamic StorageClass, its PV is provisioned automatically. Master, volume, and filer metadata are stored under `/data` on that PVC. Replication is disabled (`000`); there is no redundancy. Back up the volume and test restores. Do not delete the PVC during application updates. SeaweedFS is used because the open-source MinIO server is no longer maintained.

### Static local volume

If the cluster has no dynamic provisioner or default StorageClass, the claim remains pending until a matching PV is provided. For the existing single-node setup, [quickbite-object-store-local-pv.yaml](k8s/quickbite-object-store-local-pv.yaml) defines a retained local PV reserved for `data-object-store-0`, with the same node affinity as the database PVs. It is not included in the Kustomize bundle. Before using it:

1. Confirm the node name and filesystem path in the manifest match the intended node and storage location. Use a dedicated directory and ensure the filesystem has at least 10Gi free; Kubernetes does not enforce the local PV's declared capacity.
2. On that node, create a **new, empty** directory owned by the object-store UID and GID:

   ```sh
   sudo install -d -m 0750 -o 10001 -g 10001 /var/lib/quickbite/object-store
   ```

3. If the pending claim has no StorageClass, apply the PV separately and check the claim and StatefulSet:

   ```powershell
   kubectl apply -f .\infrastructure\k8s\quickbite-object-store-local-pv.yaml
   kubectl -n quickbite get pvc data-object-store-0
   kubectl -n quickbite rollout status statefulset/object-store
   ```

This PV has an empty `storageClassName` and only matches a claim without a StorageClass. Inspect the claim and provisioner events with `kubectl -n quickbite describe pvc data-object-store-0` if it remains pending; do not delete an existing claim or PV to force a match. Local storage is tied to this node and requires separate backups.

The S3 gateway is not exposed by ingress. The included NetworkPolicy permits only the backend pod to reach its S3 port and blocks other object-store ports; **it requires a CNI that enforces NetworkPolicy**. Internal cluster traffic is unencrypted HTTP, so deploy transport encryption and stronger network isolation before handling sensitive files. The SeaweedFS filer and volume APIs are not independently authenticated; do not expose them. S3 credentials are required, and the backend uses the bucket-scoped read-only identity. The administrator identity is for provisioning and uploads only. Rotate credentials in both the Secret's JSON and reader keys together, then restart the object-store and backend workloads.

The `quickbite-images` bucket is created at startup. To upload, use a trusted administrator machine with an S3-compatible client and an admin credential profile, temporarily port-forwarding the service:

When `QUICKBITE_POPULATE_TEST_DATA=true` (or undefined), the backend uploads its bundled illustrative food images and restaurant logos automatically. Supply `sample-access-key` and `sample-secret-key` in the object-store Secret, matching the `sample-image-writer` identity in `config.json`. Its permissions are restricted to writing `quickbite-images/sample-food/*` and `quickbite-images/sample-logos/*`; ordinary image reads still use the separate read-only identity. Add the logo permission to an existing writer before enabling logo seeding. Missing writer credentials or storage failures prevent startup. With seeding disabled, writer keys are optional. Apply updated Secrets and restart both workloads when changing the identity or its permissions.

```powershell
kubectl -n quickbite port-forward service/object-store 18333:8333
```

In another terminal, with an AWS CLI profile already configured with the administrator credentials:

```powershell
aws --profile quickbite-object-admin --endpoint-url http://127.0.0.1:18333 s3 cp .\logo.png s3://quickbite-images/logos/logo.png --content-type image/png
```

An authorized database operator can then set `restaurants.logo_object_key` or `menu_items.image_object_key` to the object key (for example `logos/logo.png`). The public catalog returns backend image URLs; it does not expose object keys or storage credentials. See the [backend API guide](../quickbite-be/README.md) for supported image types and error behavior. Only referenced catalog images are public; do not store confidential files under a key referenced by a public record. There is no application upload or administration UI. With sample seeding disabled, local development works without a running S3 server until an object-backed image is requested.

## Keycloak and authentication boundaries

Keycloak runs in production mode behind TLS-terminating ingress, with its own PostgreSQL instance. Its public URL is `https://quickbite-uaa.talaatharb.net`. Only the HTTP application port is exposed through its Service; management health endpoints remain internal. The ingress controller must overwrite forwarded headers correctly.

The imported `quickbite` realm has no demo users or embedded passwords. It defines `CUSTOMER`, `RESTAURANT_STAFF`, `DRIVER`, and `ADMIN` roles, a public `quickbite-web` client using authorization code flow with PKCE S256, and the `quickbite-api` access-token audience. Assign roles deliberately; registration and password grant flows are disabled.

- Issuer: `https://quickbite-uaa.talaatharb.net/realms/quickbite`
- Browser origin: `https://quickbite.talaatharb.net`
- Client ID: `quickbite-web`
- API audience: `quickbite-api`

Realm imports only create missing realms at startup; editing the JSON does not overwrite an existing realm. For an existing realm, retain its PostgreSQL data and update the existing `quickbite-web` client and role mappings through Keycloak administration. Confirm that its redirect URIs include `https://quickbite.talaatharb.net/*`, its web origins include `https://quickbite.talaatharb.net`, and its access token contains the `quickbite-api` audience. Add `basic` and `roles` as default client scopes so the access token contains `sub` and the assigned realm roles. `http://localhost:5173/*` and its matching web origin are only needed for local frontend development. Keep the client public, with standard flow enabled, PKCE S256, and implicit/direct-access grants disabled; do not create a browser client secret. Assign the `CUSTOMER` realm role to each customer account that should be able to check out. Replace the temporary bootstrap administrator with a managed administrative account after initial setup.

**Application login and order API authorization are implemented.** The frontend uses authorization code flow with PKCE. The backend validates the configured issuer and `quickbite-api` audience, maps Keycloak realm roles from `realm_access.roles`, and requires `CUSTOMER` for `/api/orders/**`. Restaurant catalog and image endpoints remain public. Ingress routes every path under `/api` to the backend; other backend paths remain internal. Protect any future sensitive endpoint explicitly in backend security configuration. A future integration must validate issuer, audience, and role permissions server-side, and keep client credentials out of the browser.
