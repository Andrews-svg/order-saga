-- ТЗ 5.4: таблица reserves
CREATE TABLE reserves (
    id         UUID PRIMARY KEY,
    order_id   UUID NOT NULL,
    product_id UUID NOT NULL,
    qty        INT NOT NULL CHECK (qty > 0),
    status     VARCHAR(16) NOT NULL CHECK (status IN ('ACTIVE','RELEASED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_reserves_order_id ON reserves (order_id);
CREATE INDEX idx_reserves_status ON reserves (status);
