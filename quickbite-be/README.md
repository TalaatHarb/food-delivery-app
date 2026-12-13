# Restaurant catalog

`GET /api/restaurants` is public and returns `{ "items": [...], "page": 0, "totalPages": 0, "totalElements": 0 }`. Each item has `id`, `name`, `cuisine`, `location`, nullable `logoUrl`, and boolean `sampleData`. Optional query parameters:

- `search`: case-insensitive literal substring of name, cuisine, or location; surrounding whitespace is ignored; maximum 200 characters.
- `page`: zero-based non-negative integer, default `0`.
- `size`: integer from `1` to `100`, default `9`.

Results are ordered by case-insensitive name and then ID. Invalid parameters return HTTP 400. A page beyond the last page returns an empty `items` array with the actual totals.

`GET /api/restaurants/{id}` is public and returns the same fields, nullable `description`, `openingHours`, `deliveryMinutesMin` and `deliveryMinutesMax`, plus a `menu` array. Menu items have `id`, `name`, `category`, nullable `description`, integer `priceMinor` in the currency's minor unit, ISO currency code `currency`, and nullable `imageUrl`. A missing restaurant returns HTTP 404; an empty menu is an empty array. Neither endpoint requires login.

The backend creates the `restaurants` and `menu_items` tables and adds missing image and detail columns to an existing catalog on startup. The datasource user needs permission to create and alter tables and to read them; enabling sample data also requires insert, update, and delete permissions. Catalog management is not implemented; outside of sample data, an authorized database operator must populate it separately. Restaurant IDs are unique strings up to 36 characters; names, cuisines, and locations are required and up to 200 characters. Never put customer information into these public fields. The default local H2 database is in memory and is cleared on restart; configure a persistent datasource, such as the supplied PostgreSQL deployment, for durable catalog data.

## Images

The nullable `restaurants.logo_object_key` and `menu_items.image_object_key` columns contain keys in the configured private S3 bucket. When a key is present, the catalog returns a same-origin URL for `GET /api/restaurants/{id}/logo` or `GET /api/restaurants/{id}/menu/{itemId}/image`. These public endpoints only read keys referenced by the requested restaurant or its menu item; they do not accept arbitrary object keys. Existing `logo_url` and `image_url` values remain supported as direct legacy URLs when no object key is set.

Only JPEG, PNG, GIF, WebP, and AVIF objects with the matching S3 content type and a size of at most 10 MiB are served. Missing references or objects return 404, unavailable storage returns 503, and unsupported or oversized objects return 502. Image responses are not cached. The frontend displays a placeholder when an image is unavailable. There is no upload API; administrators upload real objects and assign keys separately.

Configure `QUICKBITE_STORAGE_ENDPOINT`, `QUICKBITE_STORAGE_BUCKET`, `QUICKBITE_STORAGE_ACCESS_KEY`, and `QUICKBITE_STORAGE_SECRET_KEY` to enable S3 reads; the optional `QUICKBITE_STORAGE_REGION` defaults to `us-east-1`. Keep credentials out of source control. Without an endpoint and with sample data disabled, the application still starts, but requests for referenced S3 images return 503. See the [infrastructure guide](../infrastructure/README.md) for provisioning and upload instructions.

## Sample data

[sample-restaurants.json](src/main/resources/data/sample-restaurants.json) contains 28 sample restaurants. [sample-restaurant-details.json](src/main/resources/data/sample-restaurant-details.json) supplies illustrative menus, prices, hours and delivery estimates, not actual restaurant offerings. Logos remain empty. Sample records are marked in the API and labeled in the UI.

[sample-food-images.json](src/main/resources/data/sample-food-images.json) summarizes 35 locally AI-generated PNGs in [images](src/main/resources/images), including prompts, model, seed, SHA-256 checksums, object keys, and associated sample menu IDs. Images are reused for the same dish across restaurants; the non-food charging cable keeps its placeholder. These are illustrative pictures, not photographs of actual restaurant offerings.

After the catalog runner completes, a second command-line runner validates and uploads every bundled PNG to `sample-food/` in the configured bucket, then links sample menu records. It preserves custom image keys and non-sample records. Repeated startups replace the same reserved sample object keys without duplicating menu items. The bucket must exist. Upload failures fail startup and no new image references are written; successfully uploaded objects may remain and are safely overwritten on retry.

**Sample data enabled (including when the flag is undefined) requires configured S3**, reader credentials, and separate `QUICKBITE_STORAGE_SAMPLE_ACCESS_KEY` / `QUICKBITE_STORAGE_SAMPLE_SECRET_KEY` credentials with write access limited to `sample-food/*`. If storage or writer credentials are missing, startup fails explicitly. For local development without S3, set `QUICKBITE_POPULATE_TEST_DATA=false`. Tests use mocked uploads unless live S3 integration is explicitly enabled.

At startup the seeder inserts missing sample restaurants and **refreshes their sample fields for matching IDs**, including legacy image URLs. Object keys attached to retained sample restaurants and menu items are preserved. Obsolete sample menu items are removed; non-sample menu items are not deleted. An ID collision with a non-sample menu item fails startup instead of overwriting it. Do not enable seeding on a database containing real restaurants with those IDs. This is controlled by `quickbite.populate-test-data` (environment variable `QUICKBITE_POPULATE_TEST_DATA`); it is enabled when undefined and disabled by setting it to `false`. The Kubernetes ConfigMap disables it.

The JSON is generated from the saved listing in `sample-resturant-data.html`:

```powershell
python scripts\extract_sample_restaurants.py
```

The script uses only the Python standard library. It optionally accepts input and output paths. It uses the vendor URL slug as `id`, normalizes and deduplicates cuisines, and derives `location` from known area suffixes in the slug, using `Egypt` when none matches. It skips vendor test entries and fails on missing, duplicate, empty, or overlong values. Add new areas to `AREAS` in the script when extending the sample.

After changing the extracted catalog, regenerate the illustrative details using `python scripts\generate_sample_menus.py`. The script rejects unknown cuisines so that sample menus can be updated deliberately.

To regenerate food images using an installed local `sd15` model through image-gen-local MCP:

```powershell
python scripts\generate_sample_food_images.py --endpoint http://127.0.0.1:8764/mcp
```

The script uses only the Python standard library, stores PNGs and the manifest in backend resources, and resumes without regenerating checksum-matching files. `--limit N` bounds the number of new images. To deliberately regenerate a dish, remove its PNG first and rerun; review generated images before committing them.

Live object-store tests are opt-in with `QUICKBITE_S3_INTEGRATION_TEST=true`. Point `QUICKBITE_TEST_S3_ENDPOINT` at an isolated store with the bucket already created, and supply `QUICKBITE_TEST_S3_ADMIN_KEY` / `QUICKBITE_TEST_S3_ADMIN_SECRET`, `QUICKBITE_TEST_S3_READER_KEY` / `QUICKBITE_TEST_S3_READER_SECRET`, and `QUICKBITE_TEST_S3_SAMPLE_KEY` / `QUICKBITE_TEST_S3_SAMPLE_SECRET`. These tests upload all sample objects and check backend reads and denied writes outside the sample prefix; never target production storage.

Opening hours and delivery estimates are display-only; they do not determine availability. Delivery-area filtering, live availability, carts, and ordering are not implemented.
