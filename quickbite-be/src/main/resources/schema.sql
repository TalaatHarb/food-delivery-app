CREATE TABLE IF NOT EXISTS restaurants (
    id VARCHAR(36) PRIMARY KEY,
    name VARCHAR(200) NOT NULL,
    cuisine VARCHAR(200) NOT NULL,
    location VARCHAR(200) NOT NULL
);

ALTER TABLE restaurants ADD COLUMN IF NOT EXISTS logo_url VARCHAR(1000);
ALTER TABLE restaurants ADD COLUMN IF NOT EXISTS logo_object_key VARCHAR(1024);
ALTER TABLE restaurants ADD COLUMN IF NOT EXISTS description VARCHAR(1000);
ALTER TABLE restaurants ADD COLUMN IF NOT EXISTS opening_hours VARCHAR(200);
ALTER TABLE restaurants ADD COLUMN IF NOT EXISTS delivery_minutes_min INTEGER;
ALTER TABLE restaurants ADD COLUMN IF NOT EXISTS delivery_minutes_max INTEGER;
ALTER TABLE restaurants ADD COLUMN IF NOT EXISTS sample_data BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE restaurants ADD COLUMN IF NOT EXISTS governorate VARCHAR(100);
ALTER TABLE restaurants ADD COLUMN IF NOT EXISTS delivery_fee_minor BIGINT;
ALTER TABLE restaurants ADD COLUMN IF NOT EXISTS tax_basis_points INTEGER;
ALTER TABLE restaurants ADD COLUMN IF NOT EXISTS ordering_enabled BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE IF NOT EXISTS restaurant_delivery_areas (
    restaurant_id VARCHAR(36) NOT NULL REFERENCES restaurants(id) ON DELETE CASCADE,
    area VARCHAR(100) NOT NULL,
    PRIMARY KEY (restaurant_id, area)
);

CREATE TABLE IF NOT EXISTS menu_items (
    id VARCHAR(80) PRIMARY KEY,
    restaurant_id VARCHAR(36) NOT NULL REFERENCES restaurants(id) ON DELETE CASCADE,
    name VARCHAR(200) NOT NULL,
    category VARCHAR(200) NOT NULL,
    description VARCHAR(1000),
    price_minor INTEGER NOT NULL CHECK (price_minor >= 0),
    currency VARCHAR(3) NOT NULL,
    image_url VARCHAR(1000),
    sample_data BOOLEAN NOT NULL DEFAULT FALSE
);

ALTER TABLE menu_items ADD COLUMN IF NOT EXISTS image_object_key VARCHAR(1024);

CREATE TABLE IF NOT EXISTS customer_orders (
    id VARCHAR(36) PRIMARY KEY,
    customer_sub VARCHAR(255) NOT NULL,
    idempotency_key VARCHAR(36) NOT NULL,
    request_hash VARCHAR(64) NOT NULL,
    restaurant_id VARCHAR(36) NOT NULL REFERENCES restaurants(id),
    restaurant_name VARCHAR(200) NOT NULL,
    sample_data BOOLEAN NOT NULL,
    status VARCHAR(40) NOT NULL,
    payment_method VARCHAR(40) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    contact_name VARCHAR(200) NOT NULL,
    phone VARCHAR(40) NOT NULL,
    governorate VARCHAR(100) NOT NULL,
    delivery_area VARCHAR(100) NOT NULL,
    street_address VARCHAR(500) NOT NULL,
    building VARCHAR(100) NOT NULL,
    apartment VARCHAR(100),
    delivery_instructions VARCHAR(500),
    subtotal_minor BIGINT NOT NULL CHECK (subtotal_minor >= 0),
    delivery_fee_minor BIGINT NOT NULL CHECK (delivery_fee_minor >= 0),
    tax_basis_points INTEGER NOT NULL CHECK (tax_basis_points BETWEEN 0 AND 10000),
    tax_minor BIGINT NOT NULL CHECK (tax_minor >= 0),
    total_minor BIGINT NOT NULL CHECK (total_minor >= 0),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT customer_orders_idempotency UNIQUE (customer_sub, idempotency_key)
);

ALTER TABLE customer_orders ADD COLUMN IF NOT EXISTS restaurant_name VARCHAR(200);
UPDATE customer_orders SET restaurant_name = (
    SELECT name FROM restaurants WHERE restaurants.id = customer_orders.restaurant_id
) WHERE restaurant_name IS NULL;
ALTER TABLE customer_orders ALTER COLUMN restaurant_name SET NOT NULL;
CREATE INDEX IF NOT EXISTS customer_orders_history_idx ON customer_orders (customer_sub, created_at DESC, id DESC);

ALTER TABLE customer_orders ADD COLUMN IF NOT EXISTS demo_delivery_status VARCHAR(40);
ALTER TABLE customer_orders ADD COLUMN IF NOT EXISTS driver_name VARCHAR(100);
ALTER TABLE customer_orders ADD COLUMN IF NOT EXISTS driver_latitude DOUBLE PRECISION CHECK (driver_latitude BETWEEN -90 AND 90);
ALTER TABLE customer_orders ADD COLUMN IF NOT EXISTS driver_longitude DOUBLE PRECISION CHECK (driver_longitude BETWEEN -180 AND 180);
ALTER TABLE customer_orders ADD COLUMN IF NOT EXISTS driver_location_updated_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE customer_orders ADD COLUMN IF NOT EXISTS delivery_updated_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE customer_orders ADD COLUMN IF NOT EXISTS delivery_version INTEGER NOT NULL DEFAULT 0;
CREATE INDEX IF NOT EXISTS customer_orders_admin_idx ON customer_orders (created_at DESC, id DESC);

CREATE TABLE IF NOT EXISTS customer_profiles (
    customer_sub VARCHAR(255) PRIMARY KEY,
    name VARCHAR(100),
    phone VARCHAR(25)
);

CREATE TABLE IF NOT EXISTS customer_addresses (
    id VARCHAR(36) PRIMARY KEY,
    customer_sub VARCHAR(255) NOT NULL,
    address_hash VARCHAR(64) NOT NULL,
    contact_name VARCHAR(100) NOT NULL,
    phone VARCHAR(25) NOT NULL,
    governorate VARCHAR(100) NOT NULL,
    delivery_area VARCHAR(100) NOT NULL,
    street_address VARCHAR(300) NOT NULL,
    building VARCHAR(100) NOT NULL,
    apartment VARCHAR(100),
    delivery_instructions VARCHAR(500),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT customer_address_unique UNIQUE (customer_sub, address_hash)
);

CREATE TABLE IF NOT EXISTS quickbite_data_migrations (
    name VARCHAR(100) PRIMARY KEY
);

CREATE TABLE IF NOT EXISTS customer_order_items (
    order_id VARCHAR(36) NOT NULL REFERENCES customer_orders(id) ON DELETE CASCADE,
    menu_item_id VARCHAR(80) NOT NULL,
    name VARCHAR(200) NOT NULL,
    quantity INTEGER NOT NULL CHECK (quantity BETWEEN 1 AND 99),
    unit_price_minor BIGINT NOT NULL CHECK (unit_price_minor >= 0),
    line_total_minor BIGINT NOT NULL CHECK (line_total_minor >= 0),
    PRIMARY KEY (order_id, menu_item_id)
);

CREATE TABLE IF NOT EXISTS feature_flags (
    name VARCHAR(100) PRIMARY KEY,
    enabled BOOLEAN NOT NULL DEFAULT FALSE,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Earlier versions misspelled this flag; carry its value over to the corrected name.
UPDATE feature_flags SET name = 'AI_ASSISTANT'
WHERE name = 'AI_ASISTANT' AND NOT EXISTS (SELECT 1 FROM feature_flags WHERE name = 'AI_ASSISTANT');
DELETE FROM feature_flags WHERE name = 'AI_ASISTANT';

INSERT INTO feature_flags (name, enabled)
SELECT 'AI_ASSISTANT', FALSE WHERE NOT EXISTS (SELECT 1 FROM feature_flags WHERE name = 'AI_ASSISTANT');

CREATE TABLE IF NOT EXISTS ai_assistant_settings (
    id INTEGER PRIMARY KEY CHECK (id = 1),
    settings_json TEXT NOT NULL,
    version BIGINT NOT NULL DEFAULT 1,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS ai_assistant_settings_history (
    id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    version BIGINT NOT NULL,
    settings_json TEXT NOT NULL,
    changed_by VARCHAR(255) NOT NULL,
    changed_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- One conversation per user (user_id is the Keycloak subject). A CHECKPOINT row summarizes the
-- messages it archived. in_flight_user_id is set only while a reply streams, so the unique
-- constraint allows a single unfinished reply per user across all server instances.
CREATE TABLE IF NOT EXISTS chat_messages (
    id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    user_id VARCHAR(255) NOT NULL,
    message_type VARCHAR(20) NOT NULL
        CHECK (message_type IN ('SYSTEM', 'USER', 'ASSISTANT', 'TOOL_CALL', 'TOOL_RESULT', 'CHECKPOINT')),
    content TEXT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'COMPLETE'
        CHECK (status IN ('STREAMING', 'COMPLETE', 'INTERRUPTED', 'FAILED')),
    flagged BOOLEAN NOT NULL DEFAULT FALSE,
    flag_reason VARCHAR(100),
    provider VARCHAR(40),
    model VARCHAR(255),
    tool_name VARCHAR(200),
    tool_call_id VARCHAR(255),
    in_flight_user_id VARCHAR(255) CONSTRAINT chat_messages_one_in_flight UNIQUE,
    checkpoint_id BIGINT REFERENCES chat_messages(id),
    archived_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS chat_messages_history_idx ON chat_messages (user_id, id DESC);
