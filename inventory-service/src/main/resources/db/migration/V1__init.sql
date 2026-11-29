CREATE TABLE inventory (
    product_id     UUID PRIMARY KEY,
    available_qty  INTEGER NOT NULL CHECK (available_qty >= 0),
    reserved_qty   INTEGER NOT NULL DEFAULT 0 CHECK (reserved_qty >= 0),
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);