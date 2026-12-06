-- V5: align outbox with TZ 5.4 (canon). Was: BIGSERIAL id + status PENDING/SENT/FAILED + sent_at + TEXT payload.
-- Now: UUID id + published_at (nullable, NULL = PENDING) + JSONB payload + partial index.
-- DROP+CREATE: MVP, dev-stage, outbox is semantically a queue, no data preservation required.

DROP TABLE IF EXISTS outbox;

CREATE TABLE outbox (
    id           UUID PRIMARY KEY,
    aggregate_id UUID NOT NULL,
    event_type   VARCHAR(64) NOT NULL,
    payload      JSONB NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    published_at TIMESTAMPTZ
);

CREATE INDEX idx_outbox_unpublished ON outbox (created_at) WHERE published_at IS NULL;