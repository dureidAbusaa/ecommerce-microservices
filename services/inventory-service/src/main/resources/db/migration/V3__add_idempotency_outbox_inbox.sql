ALTER TABLE reservations ADD COLUMN operation_id UUID;
UPDATE reservations SET operation_id = id;
ALTER TABLE reservations ALTER COLUMN operation_id SET NOT NULL;
ALTER TABLE reservations ADD CONSTRAINT uq_reservations_operation_id UNIQUE (operation_id);

CREATE TABLE idempotency_records (
    scope VARCHAR(80) NOT NULL,
    idempotency_key VARCHAR(160) NOT NULL,
    request_fingerprint CHAR(64) NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('IN_PROGRESS', 'COMPLETED')),
    resource_id UUID,
    response_payload JSONB,
    created_at TIMESTAMPTZ NOT NULL,
    completed_at TIMESTAMPTZ,
    PRIMARY KEY (scope, idempotency_key)
);

CREATE TABLE outbox_messages (
    id UUID PRIMARY KEY,
    aggregate_id UUID NOT NULL,
    exchange_name VARCHAR(120) NOT NULL,
    routing_key VARCHAR(120) NOT NULL,
    message_type VARCHAR(120) NOT NULL,
    payload JSONB NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('PENDING', 'PROCESSING', 'PUBLISHED', 'FAILED')),
    attempt_count INTEGER NOT NULL DEFAULT 0 CHECK (attempt_count >= 0),
    next_attempt_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    published_at TIMESTAMPTZ,
    locked_by VARCHAR(120),
    locked_until TIMESTAMPTZ,
    last_error VARCHAR(1000),
    version BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX idx_outbox_due ON outbox_messages (status, next_attempt_at);
CREATE INDEX idx_outbox_aggregate ON outbox_messages (aggregate_id);

CREATE TABLE inbox_messages (
    message_id UUID PRIMARY KEY,
    handler VARCHAR(120) NOT NULL,
    operation_id UUID,
    status VARCHAR(20) NOT NULL CHECK (status IN ('PROCESSED', 'DEFERRED')),
    payload JSONB NOT NULL,
    received_at TIMESTAMPTZ NOT NULL,
    processed_at TIMESTAMPTZ,
    last_error VARCHAR(1000)
);
CREATE INDEX idx_inbox_operation ON inbox_messages (operation_id) WHERE operation_id IS NOT NULL;
CREATE INDEX idx_inbox_deferred ON inbox_messages (status, received_at);

