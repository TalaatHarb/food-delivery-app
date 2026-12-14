# Checkout and ordering

The current checkout is a deliberately limited first version, not a complete restaurant fulfillment workflow.

## Customer flow

- Restaurant listing and menu endpoints remain public.
- Guests can keep a single-restaurant cart in browser local storage. It contains menu display data only; checkout addresses are not persisted by the frontend.
- Checkout requires a Keycloak account with the `CUSTOMER` realm role. The frontend uses Authorization Code + PKCE through `react-oidc-context`.
- The header provides sign-in, sign-out, and the signed-in user's name. My orders lists the customer's orders and their existing statuses, with links to details. It does not implement status updates or fulfillment.
- An address is automatically saved with each successfully placed order. Checkout offers distinct addresses from the customer's past orders for reuse; changing the form creates a new address snapshot on the next order. There is no separate address deletion or editing feature; these snapshots remain part of the order record. Only the authenticated order owner can retrieve them.
- Cash on delivery is the only supported payment method. Paymob is shown as unavailable; no payment is attempted.
- The backend recalculates prices and totals from the database. The browser sends item IDs and quantities, plus a delivery address; client-supplied prices are never accepted.
- A restaurant must have `ordering_enabled=true`. New non-sample restaurant rows default to disabled. The sample-data runner enables demo ordering for its seeded restaurants.
- Sample restaurant orders are persisted with `sampleData=true` and `DEMO_ONLY`. They are not sent to a restaurant and must not be presented as accepted, prepared, or deliverable. Non-sample orders are `AWAITING_RESTAURANT`; no restaurant acceptance or fulfillment integration exists.

## API

All order endpoints require a valid bearer token with the `CUSTOMER` realm role:

- `POST /api/orders/quote` validates the cart and delivery address and returns server-calculated line prices, subtotal, delivery fee, tax, and total.
- `POST /api/orders` places an order. Supply a UUID in the `Idempotency-Key` header; retrying the same request with that key returns the existing order, while reusing it for different input returns `409 Conflict`.
- `GET /api/orders/{id}` returns an order only to its owner. Orders belonging to another customer appear as `404 Not Found`.
- `GET /api/orders?page=0&size=20` returns the customer's order summaries newest first as `{items, page, hasNext}`; `page` is non-negative and `size` is 1–100.
- `GET /api/orders/addresses` returns distinct addresses from the customer's placed orders, most recently used first. It returns no other customer's data and does not create separate address records.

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

The end-to-end guest-cart tests do not require a live Keycloak instance or database. To manually test authenticated checkout, run the backend with a database containing the sample catalog and configured image storage, then sign in with a provisioned customer account. Set `QUICKBITE_POPULATE_TEST_DATA=false` to skip sample seeding; as described in the [backend sample-data notes](../quickbite-be/README.md), enabled seeding requires its S3 reader and sample-writer configuration.
