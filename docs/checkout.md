# Checkout and ordering

The current checkout is a deliberately limited first version, not a complete restaurant fulfillment workflow.

## Customer flow

- Restaurant listing and menu endpoints remain public.
- Guests can keep a single-restaurant cart in browser local storage. It contains menu display data only; checkout addresses are not persisted by the frontend.
- Checkout requires a Keycloak account with the `CUSTOMER` realm role. The frontend uses Authorization Code + PKCE through `react-oidc-context`.
- The header provides sign-in, sign-out, and the identity-provider name. My orders lists the customer's orders and their existing statuses, with links to details and delivery tracking.
- My account shows the email from Keycloak (read-only) and allows editing a QuickBite-only name and phone number, and adding, editing, and deleting multiple delivery addresses. These changes do not update Keycloak or Google.
- A successfully placed order automatically saves its delivery address to the address book if not already present. Existing order addresses are imported once on backend startup. Edits and deletions never change past order snapshots; a deleted address can be saved again by a later order. Only the authenticated owner can access their profile and addresses.
- Cash on delivery is the only supported payment method. Paymob is shown as unavailable; no payment is attempted.
- The backend recalculates prices and totals from the database. The browser sends item IDs and quantities, plus a delivery address; client-supplied prices are never accepted.
- A restaurant must have `ordering_enabled=true`. New non-sample restaurant rows default to disabled. The sample-data runner enables demo ordering for its seeded restaurants.
- Sample restaurant orders are persisted with `sampleData=true` and `DEMO_ONLY`. They are not sent to a restaurant. Administrators can start a separately labelled delivery simulation without changing that order status. Non-sample orders start as `AWAITING_RESTAURANT`; administrators can record subsequent delivery states, but no restaurant acceptance or driver integration exists.

## API

All order endpoints require a valid bearer token with the `CUSTOMER` realm role:

- `POST /api/orders/quote` validates the cart and delivery address and returns server-calculated line prices, subtotal, delivery fee, tax, and total.
- `POST /api/orders` places an order. Supply a UUID in the `Idempotency-Key` header; retrying the same request with that key returns the existing order, while reusing it for different input returns `409 Conflict`.
- `GET /api/orders/{id}` returns an order only to its owner. Orders belonging to another customer appear as `404 Not Found`.
- `GET /api/orders/{id}/tracking` returns the owner's delivery state, driver name and last recorded location (if available). Other customers receive 404.
- `GET /api/orders?page=0&size=20` returns the customer's order summaries newest first as `{items, page, hasNext}`; `page` is non-negative and `size` is 1–100.
- `GET /api/orders/profile` and `PUT /api/orders/profile` read and update the customer's `{name, phone}`. Email is not stored here.
- `GET /api/orders/addresses` lists saved addresses. `POST /api/orders/addresses` creates one; `PUT /api/orders/addresses/{id}` updates it and `DELETE /api/orders/addresses/{id}` deletes it. A duplicate address returns 409. IDs owned by another customer return 404.

Expected order and account validation failures return a problem-details response with a human-readable `detail` and the appropriate HTTP status. No submitted address or token is included in error messages.

The backend validates the JWT issuer and the `quickbite-api` audience. It reads realm roles from Keycloak's `realm_access.roles` claim. Public restaurant and image endpoints remain unauthenticated.

The request contains `restaurantId`, menu `items` (`menuItemId` and `quantity` only), `address` (`contactName`, `phone`, `governorate`, `area`, `streetAddress`, `building`, and optional `apartment` / `instructions`), and `paymentMethod: "CASH_ON_DELIVERY"`. Placement also requires `expectedTotalMinor`, copied from the server quote; the backend compares it with its freshly calculated total and rejects stale prices. This value is only a review/change guard and is never used to calculate or persist the order total. The address is required. Delivery coverage is checked against an explicit restaurant area list first, then the configured governorate, then the restaurant location when no governorate is configured.

## Pricing and sample values

The configurable fallback values are currently illustrative, not verified legal, tax, or business policy:

- `QUICKBITE_ORDERS_DEFAULT_CURRENCY=EGP`
- `QUICKBITE_ORDERS_DEFAULT_DELIVERY_FEE_MINOR=2500` (EGP 25.00)
- `QUICKBITE_ORDERS_DEFAULT_TAX_BASIS_POINTS=1400` (14% of item subtotal, rounded half-up)

Restaurant-level `delivery_fee_minor` and `tax_basis_points` override the corresponding defaults when set. The seeded JSON contains a few examples of those overrides and explicit coverage areas. Sample prices, delivery estimates, fees, and taxes are illustrative. Quotes and sample orders must remain clearly labeled as sample data.

## Local and deployed authentication

Frontend OIDC build-time variables are `VITE_OIDC_AUTHORITY`, `VITE_OIDC_CLIENT_ID`, `VITE_OIDC_REDIRECT_URI`, and `VITE_OIDC_POST_LOGOUT_REDIRECT_URI`. Defaults target the configured QuickBite realm and `quickbite-web` client; the callback defaults to the current origin's `/checkout` route. The imported Keycloak client allows the production frontend and `http://localhost:5173` callback origins.

Backend issuer and audience are configurable as `QUICKBITE_SECURITY_ISSUER_URI` and `QUICKBITE_SECURITY_AUDIENCE`. Do not expose client secrets in the frontend; `quickbite-web` is a public PKCE client. Provision a customer account and assign it the `CUSTOMER` realm role before testing checkout. The client needs the `basic` default client scope for the access-token subject and the `roles` scope and role mapping to include `CUSTOMER`.

The realm JSON is applied when Keycloak first creates the realm. Updating this repository's import does not modify an already-existing realm: update the existing `quickbite-web` client's redirect URIs, web origins, and API audience mapper through Keycloak administration as needed. Do not deploy or change a live realm without authorization.

The backend datasource user needs permission to create the account, address, and migration tables and update them. The one-time historical address import runs transactionally during startup; back up existing data before upgrading. Run the initial migration with a single backend instance. H2 is in memory in the local setup, so profiles and saved addresses disappear on backend restart; use a persistent database for durable data.

The end-to-end guest-cart tests do not require a live Keycloak instance or database. To manually test authenticated checkout, run the backend with a database containing the sample catalog and configured image storage, then sign in with a provisioned customer account. Set `QUICKBITE_POPULATE_TEST_DATA=false` to skip sample seeding; as described in the [backend sample-data notes](../quickbite-be/README.md), enabled seeding requires its S3 reader and sample-writer configuration.

## Delivery tracking and admin dashboard

Customers see delivery tracking on `/orders/{id}`. It checks for changes every five seconds after the previous request finishes, stops after delivery, and cancels requests when leaving the page. Failed refreshes show an error and retain any last recorded state with a stale-data warning. Delivery and location recording timestamps are shown; coordinates are not presented as continuous GPS.

The lifecycle is `AWAITING_RESTAURANT` (displayed as Placed), `CONFIRMED`, `PREPARING`, `READY_FOR_PICKUP`, `OUT_FOR_DELIVERY`, then `DELIVERED`. Only the next state is accepted. A named driver must be assigned before recording pickup (`OUT_FOR_DELIVERY`); the driver cannot change after pickup. Completed deliveries cannot be changed. This slice does not implement rejection, cancellation, inventory reservation, notifications, driver accounts, dispatch, routing, geocoding or arrival estimates.

`/admin/orders` requires an account with the existing Keycloak `ADMIN` realm role. The sidebar shows the dashboard link to those accounts; API authorization is enforced independently on the server. Provision the role through Keycloak administration for your test account. The repository realm import already declares it; no live realm is modified by this feature.

The dashboard displays paginated orders and all-time counts of current states. Demo orders and their simulated states are counted separately from real orders. These counts are not revenue or payment statistics. Refresh the dashboard to pick up other administrators' changes.

All `/api/admin/orders` endpoints require a validated ADMIN bearer token:

- `GET /api/admin/orders?page=0&size=20` returns `{items, page, hasNext}` with an embedded `tracking` object for each order. Pagination limits match customer order history.
- `GET /api/admin/orders/statistics` returns `{realTotal, demoTotal, real, demo}`; the latter arrays contain `{status, count}`. Unstarted demos have the statistics state `NOT_STARTED`.
- `GET /api/admin/orders/{id}/tracking` returns delivery tracking for the selected order.
- `PUT /api/admin/orders/{id}/status` accepts `{status, expectedVersion}`.
- `PUT /api/admin/orders/{id}/driver` accepts `{driverName, expectedVersion}`.
- `PUT /api/admin/orders/{id}/location` accepts `{latitude, longitude, expectedVersion}` and is restricted to active **demo** deliveries with an assigned driver. Latitude is -90 to 90, longitude -180 to 180; both must be finite numbers.

Tracking is `{orderId, sampleData, status, nextStatus, driverName, location, updatedAt, version}`. `location` is null or `{latitude, longitude, updatedAt}`. Unstarted demos have null `status` and `AWAITING_RESTAURANT` as `nextStatus`; advancing starts their simulation. Their underlying order status remains `DEMO_ONLY` throughout. Real orders share their actual order status with tracking and do not accept manual location updates. Until a real driver GPS integration exists, their tracking view explains that only delivery status is available.

Every mutation requires the version from the last tracking response, locks the order row transactionally and increments the version on success. A stale update returns 409; refresh delivery before retrying. Updates persist in `customer_orders`, not in the browser. H2 in-memory data still disappears when the backend restarts; use the configured persistent database for durable tracking.

The React Leaflet map renders only after selecting **Show driver map**. Its code is lazy-loaded (the PWA also precaches application assets). OpenStreetMap tile requests then reveal the viewed map area to that provider, but do not include customer names, delivery addresses or bearer tokens. Tile requests send only the application origin as the `Referer` (`strict-origin-when-cross-origin`), because the [OpenStreetMap tile usage policy](https://operations.osmfoundation.org/policies/tiles/) requires one and serves an "Access blocked" tile to referrer-less requests. Attribution remains visible. Map tiles are not cached by the PWA; network failures show a tile warning and retry action while the recorded coordinates remain usable. No API key is needed. Before high-volume deployment, select a tile service whose terms and capacity fit the application; this default is not a production tile SLA.
