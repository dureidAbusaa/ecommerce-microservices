# Phase 6 – RabbitMQ asynchronous messaging

## Topology (declared idempotently by every service that uses it)
| Exchange | Type | Routing keys → queue |
|---|---|---|
| `inventory.commands` | direct | `inventory.reserve|commit|release` → `inventory.commands.q` |
| `payment.commands` | direct | `payment.process|refund` → `payment.commands.q` |
| `ecommerce.events` | topic | `inventory.*`, `payment.*` → `order.saga.events.q` |
| `ecommerce.dlx` | direct | `<queue>.dlq` → `inventory.commands.dlq`, `payment.commands.dlq`, `order.saga.events.dlq` |
All queues are durable, messages persistent, queues dead-letter to `ecommerce.dlx`.

## Envelope (schema v1, `MessageEnvelope`)
`messageId, messageType, schemaVersion, occurredAt, correlationId (=sagaId), causationId, orderId, sagaId, operationId, payload`.
Commands: `ReserveInventory, CommitInventory, ReleaseInventory, ProcessPayment, RefundPayment`.
Events: `InventoryReserved|Rejected|Committed|CommitFailed|Released|ReleaseFailed`, `PaymentSucceeded|Failed|Refunded|RefundFailed`.
Consumers reject unknown `schemaVersion` / `messageType` (→ DLQ) so versions can evolve additively.

## Reliability
- **Outbox** (`outbox_messages`): written in the business transaction; `OutboxPublisher` claims rows with
  `FOR UPDATE SKIP LOCKED` + lease, publishes with **publisher confirms and mandatory returns** (unroutable ⇒ failure,
  retried with backoff), marks `PUBLISHED`; survives broker/process outages (verified).
- **Inbox** (`inbox_messages`): `InboxProcessor` inserts `messageId`, runs the handler and writes reply outbox rows in
  **one transaction**; redelivery of a `messageId` is acknowledged without side effects.
- **Consumer acks:** AUTO ack after the handler commits; failures retry in-process (`RABBIT_CONSUMER_MAX_ATTEMPTS`,
  exponential) then are rejected without requeue → DLQ. Business outcomes (rejection, decline) are events, not failures.
- **Idempotent consumers:** same `messageId` → inbox; new `messageId` for the same `operationId` (saga re-send) → ledger/state replay.
- **Restart recovery:** all state is in PostgreSQL + durable queues; outbox leases expire, saga recovery resumes unfinished sagas.
- **Mode exclusivity:** workflow stores `workflow_mode`; async events/recovery ignore `SYNCHRONOUS` workflows, sync processing only drives the order it created.

## Operating notes
- Inspect/replay DLQs in the RabbitMQ UI (shovel the message back to its source exchange once fixed).
- Outbox rows stuck in `FAILED` (attempts exhausted) are re-driven indirectly: saga recovery re-sends the command with a new `messageId`.
