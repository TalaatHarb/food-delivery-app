# Restaurant catalog

`GET /api/restaurants` is public and returns `{ "items": [...], "page": 0, "totalPages": 0, "totalElements": 0 }`. Each item has `id`, `name`, `cuisine`, `location`, nullable `logoUrl`, and boolean `sampleData`. Optional query parameters:

- `search`: case-insensitive literal substring of name, cuisine, or location; surrounding whitespace is ignored; maximum 200 characters.
- `page`: zero-based non-negative integer, default `0`.
- `size`: integer from `1` to `100`, default `9`.

Results are ordered by case-insensitive name and then ID. Invalid parameters return HTTP 400. A page beyond the last page returns an empty `items` array with the actual totals.

`GET /api/restaurants/{id}` is public and returns the same fields, nullable `description`, `openingHours`, `deliveryMinutesMin` and `deliveryMinutesMax`, plus a `menu` array. Menu items have `id`, `name`, `category`, nullable `description`, integer `priceMinor` in the currency's minor unit, ISO currency code `currency`, and nullable `imageUrl`. A missing restaurant returns HTTP 404; an empty menu is an empty array. Neither endpoint requires login.

The backend creates the catalog, order, and customer account tables and adds missing columns on startup. The datasource user needs permission to create and alter tables, and read and write orders, profiles, and addresses; enabling sample data also requires insert, update, and delete permissions on catalog tables. Catalog management is not implemented; outside of sample data, an authorized database operator must populate it separately. Restaurant IDs are unique strings up to 36 characters; names, cuisines, and locations are required and up to 200 characters. Never put customer information into these public fields. The default local H2 database is in memory and is cleared on restart; configure a persistent datasource, such as the supplied PostgreSQL deployment, for durable data. See [checkout notes](../docs/checkout.md) for the account migration and APIs.

## Images

The nullable `restaurants.logo_object_key` and `menu_items.image_object_key` columns contain keys in the configured private S3 bucket. When a key is present, the catalog returns a same-origin URL for `GET /api/restaurants/{id}/logo` or `GET /api/restaurants/{id}/menu/{itemId}/image`. These public endpoints only read keys referenced by the requested restaurant or its menu item; they do not accept arbitrary object keys. Existing `logo_url` and `image_url` values remain supported as direct legacy URLs when no object key is set.

Only JPEG, PNG, GIF, WebP, and AVIF objects with the matching S3 content type and a size of at most 10 MiB are served. Missing references or objects return 404, unavailable storage returns 503, and unsupported or oversized objects return 502. Image responses are not cached. The frontend displays a placeholder when an image is unavailable. There is no upload API; administrators upload real objects and assign keys separately.

Configure `QUICKBITE_STORAGE_ENDPOINT`, `QUICKBITE_STORAGE_BUCKET`, `QUICKBITE_STORAGE_ACCESS_KEY`, and `QUICKBITE_STORAGE_SECRET_KEY` to enable S3 reads; the optional `QUICKBITE_STORAGE_REGION` defaults to `us-east-1`. Keep credentials out of source control. Without an endpoint and with sample data disabled, the application still starts, but requests for referenced S3 images return 503. See the [infrastructure guide](../infrastructure/README.md) for provisioning and upload instructions.

## Sample data

[sample-restaurants.json](src/main/resources/data/sample-restaurants.json) contains 28 sample restaurants. [sample-restaurant-details.json](src/main/resources/data/sample-restaurant-details.json) supplies illustrative menus, prices, hours and delivery estimates, not actual restaurant offerings. Sample records are marked in the API and labeled in the UI.

[sample-food-images.json](src/main/resources/data/sample-food-images.json) summarizes 35 locally AI-generated PNGs in [images](src/main/resources/images), including prompts, model, seed, SHA-256 checksums, object keys, and associated sample menu IDs. Images are reused for the same dish across restaurants; the non-food charging cable keeps its placeholder. These are illustrative pictures, not photographs of actual restaurant offerings.

[sample-restaurant-logos.json](src/main/resources/data/sample-restaurant-logos.json) summarizes 28 sample logos in [images/logos](src/main/resources/images/logos), recording the restaurant name, cuisine, one- or two-character initials, generation prompt, seed, font, checksum, and object key. The cuisine-themed icons are generated locally; initials are rendered separately for reliable lettering. Branch suffixes, apostrophes, and the words "and" / "restaurant" are excluded when deriving initials. These are fictional sample logos, not the restaurants' actual branding.

After the catalog runner completes, the existing image command-line runner validates all food pictures and logos, uploads them to `sample-food/` and `sample-logos/` in the configured bucket, then links sample menu and restaurant records. It preserves custom object keys and non-sample records. Repeated startups replace the same reserved sample object keys without duplicating records. The bucket must exist. Upload failures fail startup and no new food or logo references are written; successfully uploaded objects may remain and are safely overwritten on retry.

**Sample data enabled (including when the flag is undefined) requires configured S3**, reader credentials, and separate `QUICKBITE_STORAGE_SAMPLE_ACCESS_KEY` / `QUICKBITE_STORAGE_SAMPLE_SECRET_KEY` credentials with write access limited to `sample-food/*` and `sample-logos/*`. Update an existing writer's permissions to include the logo prefix before enabling seeding. If storage or writer credentials are missing, startup fails explicitly. For local development without S3, set `QUICKBITE_POPULATE_TEST_DATA=false`. Tests use mocked uploads unless live S3 integration is explicitly enabled.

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

To generate restaurant logos with the same local MCP server, install Pillow if it is missing, then run:

```powershell
python -m pip install -r scripts\requirements-images.txt
python scripts\generate_sample_restaurant_logos.py --endpoint http://127.0.0.1:8764/mcp
python -m unittest discover -s scripts -p test_generate_sample_restaurant_logos.py
```

The default lettering font is Windows Arial Bold. On other systems supply `--font` with an installed bold TrueType font path; fonts are not bundled. The script resumes checksum-matching logos and supports `--limit N`. Remove a logo PNG and rerun to deliberately regenerate it, including after changes to its cuisine or initials.

Live object-store tests are opt-in with `QUICKBITE_S3_INTEGRATION_TEST=true`. Point `QUICKBITE_TEST_S3_ENDPOINT` at an isolated store with the bucket already created, and supply `QUICKBITE_TEST_S3_ADMIN_KEY` / `QUICKBITE_TEST_S3_ADMIN_SECRET`, `QUICKBITE_TEST_S3_READER_KEY` / `QUICKBITE_TEST_S3_READER_SECRET`, and `QUICKBITE_TEST_S3_SAMPLE_KEY` / `QUICKBITE_TEST_S3_SAMPLE_SECRET`. These tests upload all sample objects and check backend reads and denied writes outside the sample prefix; never target production storage.

Opening hours and delivery estimates are display-only; they do not determine availability. The current checkout API supports server-priced cash-on-delivery orders, and sample restaurants create demo-only orders. See [checkout implementation notes](../docs/checkout.md) for API security, pricing defaults, service-area rules, and current limitations. Restaurant acceptance, inventory reservation, online payments, and fulfillment are not implemented.

## Feature flags

The `feature_flags` table holds named boolean flags; `AI_ASSISTANT` is created (off) on startup if missing.

- `GET /api/features` (public) returns `{ "AI_ASSISTANT": false, ... }`; `GET /api/features/{name}` (public) returns `{ "name", "enabled" }` or 404.
- `POST /api/admin/features` (ADMIN) with `{ "name": "NEW_FLAG", "enabled": false }` creates a flag (name: uppercase letters, digits, `_`); 409 if it exists.
- `PUT /api/admin/features/{name}` (ADMIN) with `{ "enabled": true }` sets a flag; 404 if unknown.

## AI assistant

The harness configuration is one JSON document in `ai_assistant_settings` (sections follow the harness-exp settings: `model`, `systemPrompt`, `context`, `tools`, `agentLoop`, `guardrails`, `approval`, `reply`, `speech`, `memory`, `rag`, plus a `skills` list). Every save is recorded in `ai_assistant_settings_history`. Other modules read it through `AssistantSettingsService`.

- `GET /api/admin/assistant/settings` (ADMIN) returns `{ version, updatedAt, settings }`, with defaults filled in.
- `PUT /api/admin/assistant/settings` (ADMIN) with `{ "settings": {...}, "expectedVersion": 1 }` validates and saves; a stale `expectedVersion` returns 409. The API key is stored in the database in plain text; leave it blank to use `OLLAMA_API_KEY`, `OPENAI_API_KEY` or `ANTHROPIC_API_KEY` from the server environment.
- `POST /api/assistant/chat` (public) with `{ "messages": [{ "role": "user", "content": "..." }] }` streams `text/event-stream` events `delta` (`{ "text" }`) and `tool` (`{ "name" }`, sent before a tool runs unless `reply.showToolTrace` is off) and `cart` (`{ restaurant, item, quantity }`, a dish to offer the user), then `done`, or `error` (`{ "message" }`).
  - Signed in (Bearer token): only the last message is used; earlier context comes from the stored conversation. The message and reply are saved.
  - Guest (no token): the client sends its own history (at most 200 messages) and nothing is saved.
  - It returns 404 while the `AI_ASSISTANT` flag is off, 400 for invalid input, 400 with `"flagged": true` when a guardrail blocks the message, 401 for an invalid token and 409 when two messages are sent at the same moment.
- `GET /api/assistant/messages?size=30&before=<id>` (signed in) returns the caller's own conversation, `{ messages: [{ id, role, content, status, flagged, createdAt }], nextBefore }`, oldest first within a page. Pass `nextBefore` as `before` to load the previous page; it is null when there is none. `size` is 1-100. System prompts, tool messages and checkpoints are never returned.

### Tools

The model can call these tools, none of which changes data, through the provider's native tool calling. The model must support tools; one that reports it does not is used without them.

| Tool | Returns |
| --- | --- |
| `calculate` | The result of an expression with `+ - * / %` and parentheses |
| `current_time` | The date and time in `QUICKBITE_TIME_ZONE` (default `Africa/Cairo`) |
| `my_orders` | The signed-in user's recent orders, or one order |
| `restaurant_info` | Restaurants found by name, cuisine, location or dish, with menus |
| `delivery_options` | Delivery coverage, fees and payment for an area |
| `add_to_cart` | Checks a dish and quantity, then sends the client a `cart` event |

The cart is stored in the browser, so `add_to_cart` only proposes: the chat shows a button and nothing is added until the customer presses it. The button is not saved with the conversation.

- The user comes from the access token, never from the model. Guests are asked to sign in for `my_orders`. Names, phone numbers, addresses and drivers are not sent to the model, but order contents are, so choose the provider accordingly.
- `tools.toolsEnabled` is on by default. Settings that an administrator has already saved keep their own value; turn tools on in the admin page if it is off.
- `tools.disabledTools` removes tools. There is no approval prompt yet, so with approval policy `ALL_TOOLS` only `approval.alwaysAllowedTools` are offered. Other policies offer every enabled tool.
- `agentLoop` limits each reply. When a limit is reached, the model must answer with what it has.
- Tool output that matches the prompt-injection check is withheld from the model and saved as flagged.

To add a tool, implement `AssistantTool` as a Spring component in the `assistant` package. Read other modules through their public interfaces, such as `OrderInformation` and `RestaurantCatalog`.

### Stored conversations

Each Keycloak user (`sub`) has one conversation in `chat_messages`, owned by `AssistantConversationService`.

- `message_type` is `SYSTEM`, `USER`, `ASSISTANT`, `TOOL_CALL`, `TOOL_RESULT` or `CHECKPOINT`. Tool calls and results are saved for signed-in users only. They are never returned by the API or sent to the model in later messages.
- Replies are saved about once a second while they stream, then marked `COMPLETE`, `INTERRUPTED` (stopped, or replaced by a newer message) or `FAILED`.
- Messages blocked by a guardrail are stored as flagged and never sent to the model. The checks are `prompt-injection` and `blocked-terms`; turn one off with `guardrails.disabledGuardrails`. Prompt-injection detection matches known patterns, so it reduces risk but does not catch everything.
- When the active messages reach `context.maxHistoryMessages` (at least 4), the model summarizes the older half into a `CHECKPOINT` and those messages are archived. Users still see archived messages; the model sees the summary instead. A failed summary is retried after the next message.

Chat currently applies the `model` (Ollama, OpenAI-compatible or Anthropic), `systemPrompt`, `context.maxHistoryMessages`/`pinnedContext`, `guardrails`, `tools` (except MCP), `agentLoop`, `approval.policy`/`alwaysAllowedTools`, `reply.showToolTrace` and triggered `skills` settings. MCP, RAG, memory, speech, approval timeout and other reply settings are stored but not executed yet, and replies always stream.
