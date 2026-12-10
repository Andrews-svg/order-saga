-- V6: processed_messages per TZ 5.4 (idempotency for Kafka consumers).
-- Missing in inventory V1; order has it since V1.

CREATE TABLE processed_messages (
    message_id   UUID PRIMARY KEY,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT now()
);