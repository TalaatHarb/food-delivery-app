# Restaurant catalog

`GET /api/restaurants` is public and returns `{ "items": [...], "page": 0, "totalPages": 0, "totalElements": 0 }`. Each item has `id`, `name`, `cuisine`, `location`, nullable `logoUrl`, and boolean `sampleData`. Optional query parameters:

- `search`: case-insensitive literal substring of name, cuisine, or location; surrounding whitespace is ignored; maximum 200 characters.
- `page`: zero-based non-negative integer, default `0`.
- `size`: integer from `1` to `100`, default `9`.

Results are ordered by case-insensitive name and then ID. Invalid parameters return HTTP 400. A page beyond the last page returns an empty `items` array with the actual totals.

`GET /api/restaurants/{id}` is public and returns the same fields, nullable `description`, `openingHours`, `deliveryMinutesMin` and `deliveryMinutesMax`, plus a `menu` array. Menu items have `id`, `name`, `category`, nullable `description`, integer `priceMinor` in the currency's minor unit, ISO currency code `currency`, and nullable `imageUrl`. A missing restaurant returns HTTP 404; an empty menu is an empty array. Neither endpoint requires login.

The backend creates the `restaurants` and `menu_items` tables and adds the new nullable restaurant columns to an existing catalog on startup. The datasource user needs permission to create and alter tables and to read them; enabling sample data also requires insert, update, and delete permissions. Catalog management is not implemented; outside of sample data, an authorized database operator must populate it separately. Restaurant IDs are unique strings up to 36 characters; names, cuisines, and locations are required and up to 200 characters. Never put customer information into these public fields. The default local H2 database is in memory and is cleared on restart; configure a persistent datasource, such as the supplied PostgreSQL deployment, for durable catalog data.

## Sample data

[sample-restaurants.json](src/main/resources/data/sample-restaurants.json) contains 28 sample restaurants. [sample-restaurant-details.json](src/main/resources/data/sample-restaurant-details.json) supplies illustrative menus, prices, hours and delivery estimates, not actual restaurant offerings. Logos and food images are empty. Sample records are marked in the API and labeled in the UI.

At startup the seeder inserts missing sample restaurants and **refreshes all fields of any existing restaurants with matching sample IDs**, including logos. It replaces their previously seeded menu items, but does not delete non-sample menu items. An ID collision with a non-sample menu item fails startup instead of overwriting it. Do not enable seeding on a database containing real restaurants with those IDs. This is controlled by `quickbite.populate-test-data` (environment variable `QUICKBITE_POPULATE_TEST_DATA`); it is enabled when undefined and disabled by setting it to `false`. The Kubernetes ConfigMap disables it.

The JSON is generated from the saved listing in `sample-resturant-data.html`:

```powershell
python scripts\extract_sample_restaurants.py
```

The script uses only the Python standard library. It optionally accepts input and output paths. It uses the vendor URL slug as `id`, normalizes and deduplicates cuisines, and derives `location` from known area suffixes in the slug, using `Egypt` when none matches. It skips vendor test entries and fails on missing, duplicate, empty, or overlong values. Add new areas to `AREAS` in the script when extending the sample.

After changing the extracted catalog, regenerate the illustrative details using `python scripts\generate_sample_menus.py`. The script rejects unknown cuisines so that sample menus can be updated deliberately.

Opening hours and delivery estimates are display-only; they do not determine availability. Delivery-area filtering, live availability, carts, and ordering are not implemented.
