-- order-service V1: строго по ТЗ 5.3 (стр. 196-234)
-- 🟡 осознанное отклонение: CHECK на status (инварианты саги), записано в decisions-log

CREATE TABLE orders (
    id           UUID PRIMARY KEY,
    customer_id  UUID NOT NULL,
    status       VARCHAR(32) NOT NULL CHECK (status IN ('CREATED','CONFIRMED','CANCELLED')),
    total_amount NUMERIC(12,2) NOT NULL CHECK (total_amount >= 0),
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_orders_customer_id ON orders (customer_id);
CREATE INDEX idx_orders_status ON orders (status);

CREATE TABLE order_items (
    id         UUID PRIMARY KEY,
    order_id   UUID NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    product_id UUID NOT NULL,
    qty        INT NOT NULL CHECK (qty > 0),
    price      NUMERIC(12,2) NOT NULL CHECK (price >= 0)
);
CREATE INDEX idx_order_items_order_id ON order_items (order_id);

CREATE TABLE saga_state (
    saga_id      UUID PRIMARY KEY,
    order_id     UUID NOT NULL REFERENCES orders(id),
    status       VARCHAR(32) NOT NULL CHECK (status IN ('STARTED','PRODUCT_CHECKED','RESERVED','COMPLETED','FAILED','COMPENSATING','COMPENSATED')),
    current_step VARCHAR(64) NOT NULL,
    payload      JSONB NOT NULL DEFAULT '{}'::jsonb,
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_saga_state_order_id ON saga_state (order_id);
CREATE INDEX idx_saga_state_status ON saga_state (status);

CREATE TABLE processed_messages (
    message_id   UUID PRIMARY KEY,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE outbox (
    id           UUID PRIMARY KEY,
    aggregate_id UUID NOT NULL,
    event_type   VARCHAR(64) NOT NULL,
    payload      JSONB NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    published_at TIMESTAMPTZ
);
CREATE INDEX idx_outbox_unpublished ON outbox (created_at) WHERE published_at IS NULL;
