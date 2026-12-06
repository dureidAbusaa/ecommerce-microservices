# E-Commerce Microservices

An educational e-commerce backend built with Java 21, Spring Boot 4, PostgreSQL, Spring Cloud
(Eureka, Gateway, LoadBalancer, OpenFeign), Resilience4j and RabbitMQ.

| Service | Port | Database | Role |
|---|---|---|---|
| discovery-server | 8761 | – | Eureka registry |
| api-gateway | 8080 (`GATEWAY_PORT`) | – | Edge routing (`lb://`) |
| order-service | 8081 | order_db :5433 | Order aggregate + **saga orchestrator** |
| inventory-service | 8082 | inventory_db :5434 | Stock + reservations |
| payment-service | 8083 | payment_db :5435 | Mock payments + refunds |
| RabbitMQ | 5672 / 15672 (UI) | – | Commands and events |
| platform-messaging | – (library) | – | Technical outbox / inbox / idempotency support |

## Architecture

- Database per service, hexagonal / Clean Architecture, rich domain models.
- **Asynchronous saga is the default workflow**: `POST /api/orders` persists a `PENDING` order, its saga
  state and the first commands in **one local transaction** and returns **202 Accepted**. RabbitMQ commands/events
  (versioned, schema v1) drive inventory reservation → payment → inventory commit → confirmation, or verified
  compensation → cancellation.
- Reliability: transactional **Outbox** (publisher confirms + mandatory returns), persistent **Inbox**
  (dedupe by `messageId`), persistent **idempotency ledger** (order creation, reservations, payments), bounded
  consumer retries then **DLQ**, persistent saga state with a **recovery scheduler** and Feign-based **reconciliation**.
- Synchronous Feign remains for queries/reconciliation (`/api/inventory/operations/{id}`,
  `/api/payments/operations/{id}`) and as an optional workflow mode (`ORDER_WORKFLOW_MODE=synchronous`).
  Each workflow stores its mode; the async saga never touches a synchronous workflow and vice versa.

Details: [PHASE_2.md](PHASE_2.md), [PHASE_3.md](PHASE_3.md), [PHASE_5.md](PHASE_5.md) (resilience, idempotency, saga),
[PHASE_6.md](PHASE_6.md) (RabbitMQ, outbox/inbox), [ELK_READINESS.md](ELK_READINESS.md),
[IMPLEMENTATION_PROGRESS.md](IMPLEMENTATION_PROGRESS.md) (status + handover).

## Build and test

JDK 21 and the Maven Wrapper are required. Integration tests use Testcontainers (Docker must be running).

```shell
./mvnw test                      # all modules
./mvnw -DskipTests package       # build runnable jars
```

## Run locally

```shell
cp .env.example .env
docker compose up -d order-db inventory-db payment-db rabbitmq     # PostgreSQL x3 + RabbitMQ

./mvnw -DskipTests package
java -jar services/discovery-server/target/discovery-server-0.0.1-SNAPSHOT.jar &     # wait until :8761 is up
java -jar services/inventory-service/target/inventory-service-0.0.1-SNAPSHOT.jar &
java -jar services/payment-service/target/payment-service-0.0.1-SNAPSHOT.jar &
java -jar services/order-service/target/order-service-0.0.1-SNAPSHOT.jar &
GATEWAY_PORT=8090 java -jar services/api-gateway/target/api-gateway-0.0.1-SNAPSHOT.jar &   # if :8080 is busy
```

Flyway migrations (additive only) run on startup. Swagger UI: `http://localhost:808{1,2,3}/swagger-ui.html`.
RabbitMQ UI: `http://localhost:15672` (credentials in `.env`).

## API examples

```shell
PRODUCT=$(uuidgen | tr A-Z a-z); CUSTOMER=$(uuidgen | tr A-Z a-z)

# seed stock
curl -XPOST localhost:8082/api/inventory -H 'Content-Type: application/json' \
  -d "{\"productId\":\"$PRODUCT\",\"initialQuantity\":10}"

# submit an order (202 Accepted; Idempotency-Key makes client retries safe)
curl -i -XPOST localhost:8081/api/orders -H 'Content-Type: application/json' -H 'Idempotency-Key: order-001' \
  -d "{\"customerId\":\"$CUSTOMER\",\"items\":[{\"productId\":\"$PRODUCT\",\"quantity\":2,\"unitPrice\":5.00}]}"
#   -> 202, Location: /api/orders/{id}; a repeat with the same key returns the same order (Idempotent-Replay: true);
#      the same key with a different body returns 422.

curl localhost:8081/api/orders/{id}            # poll: status PENDING -> CONFIRMED | CANCELLED, plus workflow/saga state
curl -XPOST localhost:8081/api/orders/{id}/reconcile   # query participants via Feign, apply outcomes, resend unknown commands

# deterministic failures
#   "simulatePaymentFailure": true  -> payment declined, stock released, order CANCELLED
#   quantity larger than stock      -> reservation rejected, order CANCELLED
```

Order `status` becomes `CONFIRMED` only after payment succeeded **and** all inventory is committed; it becomes
`CANCELLED` only after every reservation release (and any refund) is confirmed.
Through the gateway use the same paths on the gateway port.

## Configuration highlights

| Variable | Default | Meaning |
|---|---|---|
| `ORDER_WORKFLOW_MODE` | `asynchronous` | `synchronous` selects the legacy Feign workflow (201) |
| `SAGA_STALE_AFTER_SECONDS` | 30 | A saga idle this long is picked up by recovery |
| `SAGA_MAX_RECOVERY_ATTEMPTS` | 8 | Then `MANUAL_INTERVENTION_REQUIRED` |
| `RABBIT_CONSUMER_MAX_ATTEMPTS` | 4 | In-process retries before dead-lettering |
| `OUTBOX_MAX_ATTEMPTS` | 10 | Publish attempts before an outbox row is `FAILED` |
| `FEIGN_CONNECT_TIMEOUT_MS` / `FEIGN_READ_TIMEOUT_MS` | 2000 / 5000 | Feign timeouts (timeout = unknown outcome) |
