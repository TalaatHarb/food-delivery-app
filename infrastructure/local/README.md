# Local development with sample data

This setup runs the backend and frontend on your machine, H2 in backend memory,
and only the S3-compatible SeaweedFS service in Docker. The frontend and
backend use the existing `https://quickbite-uaa.talaatharb.net/realms/quickbite`
Keycloak realm; no local Keycloak or PostgreSQL is needed.

## Prerequisites

- JDK 25, Node.js and npm as described in the [root README](../../README.md),
  Python 3, Docker with Compose, and internet access to Keycloak.
- Free loopback ports 18333 (S3), 8080 (backend), 5173 (frontend), and 5189
  (BDD frontend). Do not point this setup at a shared or production database or
  object store: the seeder refreshes sample records and overwrites reserved
  sample image keys.
- For login, an existing authorized Keycloak account with the appropriate role,
  and `http://localhost:5173/*` and `http://localhost:5173` configured as the
  `quickbite-web` client's redirect URI and web origin respectively. This setup
  does not create accounts or change the remote realm. Use only approved test
  accounts and data; checkout creates orders in the local, ephemeral database.

The commands below use a POSIX shell (on Windows, use WSL with Docker available).
Run them from the repository root.

## Start

1. Generate unique reader and sample-writer credentials and start SeaweedFS:

   ```sh
   python3 infrastructure/local/init.py
   docker compose -p quickbite-local -f infrastructure/local/compose.yaml up -d
   docker compose -p quickbite-local -f infrastructure/local/compose.yaml logs -f object-store
   ```

   Wait for `All enabled components are running and ready to use`, then exit
   the log viewer with Ctrl+C. The S3 port is published on loopback only. The
   generated `.local` directory is ignored by Git and contains secrets; keep
   it private and do not reuse these credentials elsewhere. Re-running the
   initializer preserves them. If only one generated file exists, it fails
   rather than replacing credentials; inspect the directory before recovering.

2. In another terminal, start the backend with the generated environment:

   ```sh
   . infrastructure/local/.local/backend.env
   cd quickbite-be
   ./mvnw spring-boot:run
   ```

   Wait for the `Uploaded ... illustrative sample images` log message; the
   server can open its port before seeding finishes. Missing credentials or an
   unavailable store fail startup. H2 is reset whenever the backend stops; the object-store volume
   persists and sample images are overwritten on subsequent starts. The
   backend listens on loopback. `backend.env` explicitly sets the H2 datasource,
   sample seeding, storage credentials, and remote issuer. Avoid overriding
   these settings with other Spring configuration.

3. In a separate terminal, install frontend dependencies if needed and start
   Vite:

   ```sh
   cd quickbite-fe
   npm ci
   npm run dev -- --host localhost --port 5173 --strictPort
   ```

   Open `http://localhost:5173/restaurants`, browse the illustrative catalog
   and confirm that logos and menu pictures load. Catalog browsing is public;
   login and order access depend on the remote realm and assigned roles. The
   sample restaurants and prices are not real offerings.

## Verify

Leave the backend and object store running. Stop the development Vite server
before running BDD to avoid concurrent Vite instances sharing its cache. From
the repository root:

```sh
cd quickbite-bdd
npm ci
npx playwright install chromium
npm run typecheck
npm run test:local
npm test
```

Run the suites sequentially. `test:local` starts its own frontend on
`127.0.0.1:5189` and exercises the real local backend, H2 sample catalog,
and both logo and food images from S3 on desktop and mobile. It does not sign
in or create orders. `npm test` is the existing isolated, mocked suite; it is
not a full-stack or remote-Keycloak test. Neither suite verifies remote login.

## Stop and troubleshoot

Stop the backend and frontend with Ctrl+C. Stop the object store without
deleting its volume:

```sh
docker compose -p quickbite-local -f infrastructure/local/compose.yaml down
```

On later starts, repeat the commands above; the initializer keeps the existing
credentials and the volume remains. If the backend cannot seed images, check
the object-store logs and ensure port 18333 is free and the backend sourced
the matching `backend.env`. If login fails, check Keycloak reachability, the
account and role, and the client's localhost redirect and web-origin settings.
The [backend guide](../../quickbite-be/README.md) describes seeding and image
failure behavior.
