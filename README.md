# QuickBite

A food delivery application developed as part of the ICP-TST course. See the [product idea](docs/idea.md) for the intended features and business rules.

## Prerequisites

- Node.js 20.19 or later on the 20.x line, or Node.js 22.12 or later, and npm for the frontend and end-to-end tests.
- JDK 25 for the backend. The Maven wrapper downloads Maven when needed.

The npm lockfiles use the public npm registry so CI and container builds can install dependencies. When updating them, use `npm install --registry=https://registry.npmjs.org/` and check that private registry URLs are not committed.

Run the following commands from the repository root, using separate terminals for the frontend and backend.

For a complete local setup with sample restaurants and images, H2, a local
object store, and the hosted Keycloak realm, follow the
[local development guide](infrastructure/local/README.md). It includes a
full-stack, read-only BDD check.

## Frontend

```powershell
cd quickbite-fe
npm ci
npm run dev
```

Open the local URL printed by Vite. During development, `/dev/components` provides component and responsive layout examples; it is not available in production.

Run `npm run lint` and `npm run build` to validate the frontend. Run `npm run preview` after building to serve the production build. See the [frontend README](quickbite-fe/README.md) for routing and PWA details.

## Backend

```powershell
cd quickbite-be
.\mvnw.cmd spring-boot:run
```

On macOS or Linux, use `./mvnw spring-boot:run` instead. To run backend tests, use `.\mvnw.cmd test` on Windows or `./mvnw test` on macOS/Linux.

The public restaurant listing is available at `/restaurants`; restaurant and menu browsing does not require login. Guests can add menu items to a single-restaurant cart, while checkout and order access require a Keycloak `CUSTOMER` account. Checkout currently supports cash on delivery only; sample restaurant orders are explicitly marked demos and are never sent for fulfillment. Sample seeding loads illustrative restaurants, menus, prices, hours, generated food pictures, and cuisine-themed initial logos; it requires configured S3 and separate sample-image writer credentials. Set `QUICKBITE_POPULATE_TEST_DATA=false` to start without sample seeding or S3. See the [backend API notes](quickbite-be/README.md) and [checkout implementation notes](docs/checkout.md). Restaurant administration, online payments, and real restaurant fulfillment are not implemented.

## End-to-end tests

Install the frontend dependencies as above, then:

```powershell
cd quickbite-bdd
npm ci
npx playwright install chromium
npm run typecheck
npm test
```

The tests start their own frontend development server on `127.0.0.1:5189`; that port must be free. They cover desktop and mobile Chromium and do not require the backend. See the [BDD README](quickbite-bdd/README.md) for test structure and additional commands.

## Containers and deployment

See [infrastructure](infrastructure/README.md) for Docker image builds, GitHub Actions CI and tag releases, and Kubernetes setup with PostgreSQL, Keycloak, and TLS ingress.
