# Restaurant catalog

`GET /api/restaurants` is public and returns `{ "items": [...], "page": 0, "totalPages": 0, "totalElements": 0 }`. Each item has `id`, `name`, `cuisine`, and `location`. Optional query parameters:

- `search`: case-insensitive literal substring of name, cuisine, or location; surrounding whitespace is ignored; maximum 200 characters.
- `page`: zero-based non-negative integer, default `0`.
- `size`: integer from `1` to `100`, default `9`.

Results are ordered by case-insensitive name and then ID. Invalid parameters return HTTP 400. A page beyond the last page returns an empty `items` array with the actual totals.

The backend creates the `restaurants` table at startup if it does not exist. The datasource user needs permission to create the table on initial startup and read it thereafter. Catalog management is not implemented; outside of sample data, an authorized database operator must populate it separately. The table contains required `id` (unique string, maximum 36 characters), `name`, `cuisine`, and `location` (each maximum 200 characters). Never put customer information into these public fields. The default local H2 database is in memory and is cleared on restart; configure a persistent datasource, such as the supplied PostgreSQL deployment, for durable catalog data. Schema initialization only creates the initial table and does not migrate existing tables.

## Sample data

[sample-restaurants.json](src/main/resources/data/sample-restaurants.json) contains 28 sample restaurants. At startup, the backend inserts any of them whose `id` is not already present. It does not overwrite or delete existing rows, so restarts are safe. This is controlled by the `quickbite.populate-test-data` property (environment variable `QUICKBITE_POPULATE_TEST_DATA`). It is enabled when undefined; set it to `false` to disable it. The Kubernetes ConfigMap disables it.

The JSON is generated from the saved listing in `sample-resturant-data.html`:

```powershell
python scripts\extract_sample_restaurants.py
```

The script uses only the Python standard library. It optionally accepts input and output paths. It uses the vendor URL slug as `id`, normalizes and deduplicates cuisines, and derives `location` from known area suffixes in the slug, using `Egypt` when none matches. It skips vendor test entries and fails on missing, duplicate, empty, or overlong values. Add new areas to `AREAS` in the script when extending the sample.

No delivery-area, opening-hours, or availability information exists yet, so the listing does not filter on them and does not imply a restaurant can currently accept orders.
