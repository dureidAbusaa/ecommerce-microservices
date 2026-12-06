# Phase 5 – Resilience, Idempotency, Saga

## Resilience4j (order-service → inventory/payment, Feign adapters)
- Circuit breakers `inventory`, `payment`, bulkheads (semaphore, no queueing), configured in `application.yaml`.
  Only transport failures (unavailable / timeout / 5xx) are recorded; business rejections are not.
- Retries (`inventoryLookup`, `paymentLookup`, exponential backoff) apply **only to idempotent calls**: queries by
  operation/ID and refund-by-ID (already-refunded is a no-op). Reserve/commit/release/payment commands are never
  retried blindly in-process; their safety comes from idempotent operation IDs and saga re-sends.
- Timeouts: Feign connect 2 s / read 5 s. **A timeout is an unknown outcome**, never a failure: the sync workflow
  parks in `INCOMPLETE_UNKNOWN`; the async saga keeps the operation `*_REQUESTED` and the recovery loop resolves it.

## Persistent idempotency
| Scope | Mechanism |
|---|---|
| Order creation | `Idempotency-Key` header → `idempotency_records(scope='orders.create')`, SHA-256 request fingerprint; replay returns the same order, different body → 422 |
| Inventory reserve | ledger `inventory.reserve` keyed by `operationId`: first outcome (RESERVED / REJECTED / UNKNOWN_PRODUCT / CANCELLED tombstone) replayed forever; fingerprint mismatch → conflict |
| Inventory commit / release | addressed by the reserve `operationId`; state-based and idempotent (COMMITTED→commit = no-op, RELEASED→release = no-op, opposite transition = definitive failure). A release that arrives **before** its reserve writes a tombstone so the late reserve is rejected |
| Payment | `operation_id` unique + ledger `payment.process`; replay returns the original payment (including DECLINED) |
| Refund | addressed by payment `operationId`, row-locked, REFUNDED → REFUNDED no-op; only SUCCESS payments refundable |
Ledger rows are written in the **same transaction** as the business change, so a key is never visible without its outcome.
Concurrent duplicates serialize on `INSERT … ON CONFLICT DO NOTHING`.

## Saga (order-service `OrderWorkflow` + `OrderSagaService`)
State lives in `order_workflows` / `order_workflow_reservations` (saga id, status, per-reservation status, payment
state, operation IDs, attempts, next retry, optimistic `version`).

```
ORDER_CREATED → RESERVING_INVENTORY → PROCESSING_PAYMENT → COMMITTING_INVENTORY (sequential) → COMPLETED (order CONFIRMED)
        any rejection / payment decline / first-commit failure → COMPENSATING (release all, refund if captured)
        → CANCELLED (order CANCELLED, only after every release/refund is confirmed)
```
Saga status: `IN_PROGRESS, COMPENSATING, COMPLETED, COMPENSATED, RECOVERY_REQUIRED, MANUAL_INTERVENTION_REQUIRED`.
- Commits are sequential so a failure before any commit can be fully compensated; a failure after a partial commit
  goes to `MANUAL_INTERVENTION_REQUIRED` (order stays `PENDING`).
- Compensation releases reservations whose reply is unknown by **operation ID**, so a lost reply never strands stock.
- **Short transactions / concurrency:** each event is one transaction holding a `FOR UPDATE` lock on the workflow row;
  no remote call happens under a lock. Inventory/payment rows use pessimistic locks for reserve/commit/release/refund.
- **Recovery** (`SagaRecoveryService`, every 10 s): finds stale async sagas, queries participants **by operation ID
  through Feign (no transaction open)**, applies definitive outcomes through the same transition code, re-sends commands
  still unknown (participants replay stored outcomes), backs off exponentially, escalates after
  `SAGA_MAX_RECOVERY_ATTEMPTS`. `POST /api/orders/{id}/reconcile` triggers one pass on demand.

## Known limitations
- Unit prices are client-supplied (training only). Mock payment processor.
- Synchronous-mode workflows interrupted by a crash are not auto-recovered (only visible via GET); use async mode.
- `MANUAL_INTERVENTION_REQUIRED` has no operator UI; inspect `order_workflows.last_outcome/failure_details`.
