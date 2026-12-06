-- Additive: payment context needed to (re)issue payment commands from persisted state, workflow ownership
-- (prevents synchronous and asynchronous processing of the same order) and explicit payment state.
ALTER TABLE order_workflows
    ADD COLUMN workflow_mode VARCHAR(20) NOT NULL DEFAULT 'SYNCHRONOUS',
    ADD COLUMN payment_state VARCHAR(20) NOT NULL DEFAULT 'NONE',
    ADD COLUMN currency VARCHAR(3) NOT NULL DEFAULT 'USD',
    ADD COLUMN payment_method VARCHAR(20) NOT NULL DEFAULT 'MOCK',
    ADD COLUMN simulate_payment_failure BOOLEAN NOT NULL DEFAULT FALSE,
    ADD CONSTRAINT chk_order_workflows_mode CHECK (workflow_mode IN ('SYNCHRONOUS', 'ASYNCHRONOUS')),
    ADD CONSTRAINT chk_order_workflows_payment_state CHECK (payment_state IN (
        'NONE', 'REQUESTED', 'SUCCEEDED', 'FAILED', 'REFUND_REQUESTED', 'REFUNDED'));

UPDATE order_workflows SET payment_state = CASE
    WHEN processing_status = 'PAYMENT_DECLINED' THEN 'FAILED'
    WHEN payment_id IS NOT NULL THEN 'SUCCEEDED'
    ELSE 'NONE' END;

ALTER TABLE order_workflow_reservations
    DROP CONSTRAINT order_workflow_reservations_status_check,
    ADD CONSTRAINT order_workflow_reservations_status_check CHECK (
        status IN ('REQUESTED', 'RESERVED', 'REJECTED', 'RELEASE_REQUESTED',
                   'RELEASED', 'COMMIT_REQUESTED', 'COMMITTED'));

CREATE INDEX idx_order_workflows_mode_recovery
    ON order_workflows (workflow_mode, saga_status, updated_at);
