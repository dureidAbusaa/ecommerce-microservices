-- Legacy synchronous workflows could only be cancelled after an explicit payment decline,
-- so a cancelled workflow that holds a payment reference never captured money.
UPDATE order_workflows
SET payment_state = 'FAILED'
WHERE workflow_mode = 'SYNCHRONOUS' AND processing_status = 'CANCELLED'
  AND payment_id IS NOT NULL AND payment_state = 'SUCCEEDED';
