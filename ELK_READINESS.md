# ELK readiness (inventory of what exists today — no ELK code is included)

> Update: Phase 7 application code now exists — see [ELK_INTEGRATION.md](ELK_INTEGRATION.md). Statements below about "no MDC / no JSON logging" describe the earlier state.
Phase 7 is **not implemented**: no Elasticsearch/Logstash/Kibana/Filebeat config, no JSON logging, no MDC, no HTTP correlation
filter, no tracing, no Prometheus/Grafana. Logging is plain SLF4J on the console.

## Services, ports, health
| Service | Port | Actuator exposure (`/actuator/…`) | Log service tag |
|---|---|---|---|
| discovery-server | 8761 | health, info | `[discovery-server]` |
| api-gateway | 8080 (`GATEWAY_PORT`) | health, info, gateway | `[api-gateway]` |
| order-service | 8081 | health, info, metrics | `[order-service]` |
| inventory-service | 8082 | health, info, metrics | `[inventory-service]` |
| payment-service | 8083 | health, info, metrics | `[payment-service]` |
| RabbitMQ | 5672 AMQP / 15672 management | – | – |
PostgreSQL: order 5433, inventory 5434, payment 5435. Health details are hidden (`show-details: never`).

## Existing log format
Spring Boot default console pattern: `timestamp LEVEL pid --- [service-name] [thread] logger : message`. The service name is
already in the line (`spring.application.name`). Message text uses `key=value` pairs, e.g.
`Saga event applied orderId=… sagaId=… event=PaymentSucceeded status PROCESSING_PAYMENT -> COMMITTING_INVENTORY sagaStatus=IN_PROGRESS`.

## Business identifiers present in log messages
| Identifier | Where | Meaning |
|---|---|---|
| `orderId` | order/inventory/payment/gateway-free logs, every message envelope | Primary business key |
| `sagaId` | order saga logs, envelope (`correlationId` = `sagaId`) | One saga per async order |
| `operationId` | inventory/payment command+reply logs, envelope | Idempotency key of one remote operation |
| `messageId`, `causationId` | consumer/outbox logs, envelope | Message identity and the command it answers |
| `reservationId`, `productId`, `paymentId` | domain logs | Entity ids |
| `Idempotency-Key` | HTTP header only (not logged); resulting `orderId` is logged on replay | Client retry key |
| gateway: `method path status durationMs` | `RequestLoggingFilter` | Edge request line (no correlation id by design) |
Envelope metadata (`messageId, correlationId, causationId, orderId, sagaId, operationId, messageType, schemaVersion`) is also
persisted in `outbox_messages.payload` / `inbox_messages.payload`, which allows after-the-fact correlation without MDC.

## Key log lines to alert/search on
- `Created pending order … mode=…`, `Saga started`, `Saga event applied`, `Confirmed order`, `Cancelled order … after verified compensation`
- `Saga recovery pass … attempt=N observed=N resent=N` (WARN) – an order is stuck/unknown
- `Outbox publication failed … attempt=N` (ERROR) – broker unreachable or **unroutable** message
- `Published outbox message messageId=… type=…`
- `Received inventory|payment command|saga event type=…`, `Duplicate … skipped messageId=…`
- `Reservation rejected operationId=…`, `Replaying stored … outcome operationId=…`
- `Inventory … inconclusive` / `Payment reconciliation query inconclusive` (WARN)
- sync workflow: `Remote operation incomplete orderId=… step=…`, `Compensation failed`, `Inventory commit incomplete`

## Failure scenarios worth dashboards
| Scenario | Observable signal |
|---|---|
| Insufficient stock | `Reservation rejected`, order `CANCELLED`, `failureDetails` “Inventory unavailable…” |
| Payment declined | `PaymentFailed`, saga `COMPENSATING` → `COMPENSATED` |
| Broker down | `Outbox publication failed`; `outbox_messages` PENDING grows; orders still accepted (202) |
| Unroutable/misconfigured binding | `Message was unroutable` + `Returned message but no callback available` |
| Lost/slow participant | `Saga recovery pass … resent>0`; `recoveryAttempts` in `GET /api/orders/{id}` |
| Poison message | RabbitMQ `*.dlq` depth > 0; listener retry WARN/ERROR then rejection |
| Duplicate delivery | `Duplicate … skipped` / `Replaying stored …` (expected, harmless) |
| Retries exhausted | saga `MANUAL_INTERVENTION_REQUIRED` (`order_workflows`), outbox row `FAILED` |
| Circuit breaker open (sync/reconcile Feign) | `CallNotPermittedException` / “inconclusive” warnings |

## Queryable state (no logs needed)
`GET /api/orders/{id}` → `workflow.{processingStatus, sagaStatus, paymentState, reservations[], recoveryAttempts, nextRetryAt, failureDetails}`;
tables `order_workflows`, `outbox_messages`, `inbox_messages`, `idempotency_records` in each service DB.
