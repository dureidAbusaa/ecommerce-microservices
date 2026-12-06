-- Persistent correlation id so saga recovery, retries and compensation keep the original request's identity.
ALTER TABLE order_workflows ADD COLUMN correlation_id UUID;
UPDATE order_workflows SET correlation_id = saga_id WHERE correlation_id IS NULL;
