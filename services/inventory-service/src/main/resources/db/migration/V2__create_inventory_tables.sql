CREATE TABLE inventory (
    id UUID PRIMARY KEY,
    product_id UUID NOT NULL UNIQUE,
    available_quantity INTEGER NOT NULL CHECK (available_quantity >= 0),
    reserved_quantity INTEGER NOT NULL CHECK (reserved_quantity >= 0),
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0 CHECK (version >= 0)
);

CREATE INDEX idx_inventory_product_id ON inventory (product_id);

CREATE TABLE reservations (
    id UUID PRIMARY KEY,
    inventory_id UUID NOT NULL REFERENCES inventory(id) ON DELETE RESTRICT,
    order_id UUID NOT NULL,
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    status VARCHAR(20) NOT NULL CHECK (status IN ('RESERVED', 'RELEASED', 'COMMITTED')),
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_reservations_inventory_id ON reservations (inventory_id);
CREATE INDEX idx_reservations_order_id ON reservations (order_id);
CREATE INDEX idx_reservations_status ON reservations (status);
