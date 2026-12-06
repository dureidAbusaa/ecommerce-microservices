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

CREATE INDEX idx_idempotency_created_at ON idempotency_records (created_at);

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

ALTER TABLE order_workflows
    ADD COLUMN saga_id UUID,
    ADD COLUMN saga_status VARCHAR(40),
    ADD COLUMN current_step VARCHAR(80),
    ADD COLUMN payment_operation_id UUID,
    ADD COLUMN refund_operation_id UUID,
    ADD COLUMN attempt_count INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN next_retry_at TIMESTAMPTZ,
    ADD COLUMN last_error VARCHAR(1000),
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN claimed_by VARCHAR(120),
    ADD COLUMN claim_until TIMESTAMPTZ;

UPDATE order_workflows
SET saga_id = gen_random_uuid(),
    saga_status = CASE
        WHEN processing_status = 'COMPLETED' THEN 'COMPLETED'
        WHEN processing_status = 'CANCELLED' THEN 'COMPENSATED'
        ELSE 'RECOVERY_REQUIRED'
    END,
    current_step = processing_status,
    last_error = failure_details;

ALTER TABLE order_workflows
    ALTER COLUMN saga_id SET NOT NULL,
    ALTER COLUMN saga_status SET NOT NULL,
    ALTER COLUMN current_step SET NOT NULL,
    ADD CONSTRAINT uq_order_workflows_saga_id UNIQUE (saga_id),
    ADD CONSTRAINT chk_order_workflows_saga_status CHECK (saga_status IN (
        'IN_PROGRESS', 'COMPENSATING', 'COMPLETED', 'COMPENSATED',
        'RECOVERY_REQUIRED', 'MANUAL_INTERVENTION_REQUIRED'
    ));

CREATE INDEX idx_order_workflows_recovery
    ON order_workflows (saga_status, next_retry_at)
    WHERE saga_status IN ('IN_PROGRESS', 'COMPENSATING', 'RECOVERY_REQUIRED');

ALTER TABLE order_workflow_reservations
    ADD COLUMN operation_id UUID,
    ADD COLUMN commit_operation_id UUID,
    ADD COLUMN release_operation_id UUID;

UPDATE order_workflow_reservations SET operation_id = reservation_id;

ALTER TABLE order_workflow_reservations
    DROP CONSTRAINT order_workflow_reservations_pkey,
    DROP CONSTRAINT order_workflow_reservations_status_check;

ALTER TABLE order_workflow_reservations
    ALTER COLUMN operation_id SET NOT NULL,
    ALTER COLUMN reservation_id DROP NOT NULL,
    ADD CONSTRAINT order_workflow_reservations_pkey PRIMARY KEY (order_id, operation_id),
    ADD CONSTRAINT order_workflow_reservations_status_check CHECK (
        status IN ('REQUESTED', 'RESERVED', 'REJECTED', 'RELEASE_REQUESTED',
                   'RELEASED', 'COMMIT_REQUESTED', 'COMMITTED')
    );

CREATE UNIQUE INDEX uq_workflow_reservation_remote_id
    ON order_workflow_reservations (reservation_id)
    WHERE reservation_id IS NOT NULL;

