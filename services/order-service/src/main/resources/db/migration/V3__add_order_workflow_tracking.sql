CREATE TABLE order_workflows (
    order_id UUID PRIMARY KEY REFERENCES orders(id) ON DELETE RESTRICT,
    processing_status VARCHAR(40) NOT NULL CHECK (processing_status IN (
        'ORDER_CREATED', 'RESERVING_INVENTORY', 'INVENTORY_RESERVED', 'PROCESSING_PAYMENT',
        'PAYMENT_DECLINED', 'PAYMENT_SUCCESSFUL', 'COMMITTING_INVENTORY', 'COMPLETED',
        'COMPENSATING', 'CANCELLED', 'INCOMPLETE_UNKNOWN', 'COMMIT_INCOMPLETE', 'COMPENSATION_FAILED'
    )),
    payment_id UUID,
    last_outcome VARCHAR(255),
    failure_details VARCHAR(1000),
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_order_workflows_processing_status ON order_workflows (processing_status);
CREATE INDEX idx_order_workflows_payment_id ON order_workflows (payment_id) WHERE payment_id IS NOT NULL;

CREATE TABLE order_workflow_reservations (
    order_id UUID NOT NULL REFERENCES order_workflows(order_id) ON DELETE CASCADE,
    reservation_id UUID NOT NULL UNIQUE,
    product_id UUID NOT NULL,
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    status VARCHAR(20) NOT NULL CHECK (status IN ('RESERVED', 'RELEASED', 'COMMITTED')),
    PRIMARY KEY (order_id, reservation_id)
);

CREATE INDEX idx_order_workflow_reservations_product_id ON order_workflow_reservations (product_id);
