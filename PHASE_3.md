# Phase 3 — Inter-Service Communication and Integration

Phase 3 connects the Order, Inventory, and Payment services through synchronous REST calls. The Order Service is the workflow orchestrator: it persists an order, reserves stock, processes a deterministic mock payment, commits stock, and only then confirms the order.

This phase deliberately does not add service discovery, a gateway, messaging, circuit breakers, automatic retries, distributed transactions, or a full Saga implementation.

## Architecture

Each service still owns its domain model, API contract, and PostgreSQL database. No service imports another service's domain or JPA types and no cross-database relationships exist.

The Order Service uses the following dependency direction:

```text
Presentation -> Application -> Domain
                       ^
                       |
              Infrastructure adapters
```

- **Domain** contains `Order`, `OrderWorkflow`, their invariants, statuses, and repository abstractions. It has no Spring, Feign, HTTP, or JPA dependencies.
- **Application** contains the purchase use case, short transaction services, outbound ports, application request/result models, and integration exceptions.
- **Infrastructure** implements the application ports with OpenFeign and implements domain repositories with JPA.
- **Presentation** validates HTTP input, maps it to application commands, and maps application results to API responses.

`InventoryGateway` and `PaymentGateway` are application-layer ports. The orchestration use case depends on these capabilities rather than on Feign. `InventoryGatewayAdapter` and `PaymentGatewayAdapter` translate between application models and the remote HTTP contracts. This is Dependency Inversion and Ports and Adapters in practice: replacing OpenFeign with another HTTP client would not change the domain or orchestration code.

### Why OpenFeign

OpenFeign provides declarative, interface-based REST clients that integrate with Spring configuration, validation, Jackson, and exception handling. It reduces repetitive HTTP client code while keeping the wire contract explicit. The Order Service uses a compatible Spring Cloud BOM and `spring-cloud-starter-openfeign`; URLs are explicit rather than discovered through Eureka.

The configured defaults are:

```yaml
spring:
  cloud:
    openfeign:
      client:
        config:
          default:
            connect-timeout: ${FEIGN_CONNECT_TIMEOUT_MS:2000}
            read-timeout: ${FEIGN_READ_TIMEOUT_MS:5000}

services:
  inventory:
    url: ${INVENTORY_SERVICE_URL:http://localhost:8082}
  payment:
    url: ${PAYMENT_SERVICE_URL:http://localhost:8083}
```

Feign's retryer is explicitly `Retryer.NEVER_RETRY`. Retrying a reservation or payment after a connection loss or timeout can duplicate a state-changing operation when the first request actually reached the remote service.

## Synchronous Communication

Synchronous REST is easy to follow and gives an immediate purchase result, but it couples request latency and availability to every service in the call chain. Asynchronous messaging would decouple availability and support durable processing, but it introduces eventual consistency, message ordering, idempotency, and more operational infrastructure. Phase 3 intentionally chooses synchronous communication so those trade-offs remain visible before messaging is introduced later.

The Order Service uses orchestration rather than choreography. One application service explicitly controls the workflow and compensation. This gives a readable learning example, but it also concentrates workflow knowledge in the Order Service. In choreography, services would react to events without a central coordinator; that is outside this phase.

## Purchase Workflow

`POST /api/orders` performs the complete workflow:

1. Validate the request and construct a `PENDING` Order aggregate.
2. Persist the order and a workflow record in a short local transaction.
3. Combine repeated product IDs into one inventory reservation quantity.
4. Reserve every required product, recording each reservation identifier immediately.
5. Process the total payment and record its identifier and result.
6. Commit every reservation, recording every commit checkpoint.
7. Confirm the Order through its domain method and mark the workflow complete.

The public business status remains `PENDING`, `CONFIRMED`, or `CANCELLED`. Technical progress is stored separately as `OrderProcessingStatus`, because a pending order may be legitimately waiting, compensating, or in an unknown remote state.

### Successful order

```mermaid
sequenceDiagram
    participant C as Client
    participant O as Order Service
    participant I as Inventory Service
    participant P as Payment Service
    C->>O: POST /api/orders
    O->>O: Persist PENDING order + workflow
    O->>I: Reserve each product
    I-->>O: Reservation IDs
    O->>O: Persist reservation checkpoints
    O->>P: Process total payment
    P-->>O: SUCCESS + payment ID
    O->>O: Persist payment checkpoint
    O->>I: Commit each reservation
    I-->>O: COMMITTED
    O->>O: Confirm order + complete workflow
    O-->>C: 201 CONFIRMED
```

### Insufficient inventory

```mermaid
sequenceDiagram
    participant C as Client
    participant O as Order Service
    participant I as Inventory Service
    participant P as Payment Service
    C->>O: POST /api/orders
    O->>O: Persist PENDING order
    O->>I: Reserve stock
    I-->>O: 409 insufficient stock
    Note over O,P: Payment is never called
    O->>O: Cancel order after compensation is confirmed
    O-->>C: 409 with orderId
```

### Partial reservation failure

```mermaid
sequenceDiagram
    participant C as Client
    participant O as Order Service
    participant I as Inventory Service
    C->>O: Multi-product order
    O->>I: Reserve product A
    I-->>O: RESERVED r1
    O->>O: Persist r1
    O->>I: Reserve product B
    I-->>O: 409 insufficient stock
    O->>I: Release r1
    I-->>O: RELEASED
    O->>O: Persist release and cancel order
    O-->>C: 409 with orderId
```

### Payment rejection

```mermaid
sequenceDiagram
    participant C as Client
    participant O as Order Service
    participant I as Inventory Service
    participant P as Payment Service
    C->>O: POST /api/orders
    O->>I: Reserve stock
    I-->>O: Reservation IDs
    O->>P: Process payment
    P-->>O: FAILED + payment ID
    O->>O: Persist failed payment reference
    O->>I: Release all reservations
    I-->>O: RELEASED
    O->>O: Cancel order
    O-->>C: 409 with orderId
```

### Payment timeout and unknown outcome

```mermaid
sequenceDiagram
    participant C as Client
    participant O as Order Service
    participant I as Inventory Service
    participant P as Payment Service
    C->>O: POST /api/orders
    O->>I: Reserve stock
    I-->>O: Reservation IDs
    O->>P: Process payment
    Note over O,P: Read timeout; payment may have executed
    O->>O: Mark INCOMPLETE_UNKNOWN
    Note over O,I: Do not release or cancel based on an assumption
    O-->>C: 504 with orderId
```

### Inventory commit failure after payment

```mermaid
sequenceDiagram
    participant C as Client
    participant O as Order Service
    participant I as Inventory Service
    participant P as Payment Service
    C->>O: POST /api/orders
    O->>I: Reserve stock
    I-->>O: Reservation IDs
    O->>P: Process payment
    P-->>O: SUCCESS + payment ID
    O->>I: Commit reservation
    Note over O,I: Failure or unknown outcome
    O->>O: Mark COMMIT_INCOMPLETE
    Note over O,P: Do not blindly refund
    O-->>C: 502/503/504 with orderId
```

## Failure and Compensation Policy

| Situation | Action | HTTP result |
| --- | --- | --- |
| Insufficient inventory | Release earlier reservations, then cancel | `409 Conflict` |
| Explicit payment decline | Preserve failed payment, release reservations, then cancel | `409 Conflict` |
| Confirmed connection failure | Preserve pending order and workflow references | `503 Service Unavailable` |
| Read timeout | Treat outcome as unknown; do not assume failure | `504 Gateway Timeout` |
| Unexpected remote response/server failure | Preserve incomplete workflow for investigation | `502 Bad Gateway` |
| Payment succeeded but stock commit failed | Do not confirm and do not blindly refund | `502`, `503`, or `504` |
| Release/compensation failed | Do not mark the order cancelled | `502 Bad Gateway` |

A timeout only proves that the caller stopped waiting. The remote service may have committed its local transaction and lost the response. Automatic retry, cancellation, release, or refund could therefore duplicate or reverse the wrong operation. Phase 3 records `paymentId`, reservation IDs, processing status, last outcome, and failure details so the incomplete operation can be identified.

The compensation implemented here is intentionally basic. It handles known, synchronous business outcomes. It does not provide atomicity, exactly-once execution, crash recovery, or automatic reconciliation.

## Transactions and Persistence

Each service uses only local database transactions. The Order Service persists important checkpoints using short `@Transactional` methods in `OrderTransactionService`; `OrderProcessingService` itself is not transactional. Consequently, no database transaction or connection is held while waiting for Inventory or Payment HTTP responses.

`@Transactional` cannot make changes across three independent databases atomic. If the process crashes between a remote change and the next checkpoint, persisted state may lag reality. A future phase needs durable commands/events, idempotency keys, reconciliation, and a Saga or equivalent recovery mechanism.

The Order Service adds Flyway migration `V3__add_order_workflow_tracking.sql`:

- `order_workflows` stores one workflow per local order, its current processing step, payment reference, outcome, failure detail, and timestamp.
- `order_workflow_reservations` stores reservation references, products, quantities, statuses, and their stable ordering.

The foreign key from workflow to order is local to the Order database. Remote Inventory and Payment identifiers are plain UUID references, not cross-service foreign keys.

## REST Contracts

### Order Service — port 8081

| Method | Endpoint | Purpose |
| --- | --- | --- |
| `POST` | `/api/orders` | Execute the complete purchase workflow |
| `GET` | `/api/orders` | List orders with workflow information |
| `GET` | `/api/orders/{id}` | Get one order and its workflow |
| `GET` | `/api/orders/customer/{customerId}` | List a customer's orders |

The Phase 2 manual confirmation and cancellation endpoints were removed. They could bypass successful payment and inventory commitment.

### Inventory Service — port 8082

Existing create, list, lookup, restock, reserve, release, and commit operations remain available. Phase 3 adds:

| Method | Endpoint | Purpose |
| --- | --- | --- |
| `GET` | `/api/inventory/reservations/{id}` | Retrieve a reservation by its integration reference |

### Payment Service — port 8083

The existing endpoints are used without schema changes:

| Method | Endpoint | Purpose |
| --- | --- | --- |
| `POST` | `/api/payments` | Process a deterministic mock payment |
| `GET` | `/api/payments/{id}` | Get a payment |
| `GET` | `/api/payments/order/{orderId}` | List payments for an order |
| `POST` | `/api/payments/{id}/refund` | Refund a successful payment |

OpenAPI UIs are available at `http://localhost:<port>/swagger-ui.html`.

### Example purchase request

```json
{
  "customerId": "c3070001-0000-4000-8000-000000000001",
  "items": [
    {
      "productId": "d3070001-0000-4000-8000-000000000001",
      "quantity": 2,
      "unitPrice": 12.50
    }
  ],
  "currency": "USD",
  "paymentMethod": "MOCK",
  "simulatePaymentFailure": false
}
```

`currency` defaults to `USD` and `paymentMethod` defaults to `MOCK` for compatibility with Phase 2 requests. `simulatePaymentFailure: true` deterministically produces a failed mock payment. No card number, CVV, or credentials are accepted or stored.

Prices are still supplied by the client because Product Service integration does not exist yet. **A production system must obtain authoritative prices from a trusted catalog or pricing service; client-supplied prices must never be trusted.**

## Running the Services

Requirements: JDK 21 and Docker with Compose.

```shell
cp .env.example .env
docker compose up -d
./mvnw test
```

Start each service in a separate terminal from the repository root:

```shell
./mvnw -pl services/inventory-service spring-boot:run
./mvnw -pl services/payment-service spring-boot:run
./mvnw -pl services/order-service spring-boot:run
```

Check health:

```shell
curl http://localhost:8081/actuator/health
curl http://localhost:8082/actuator/health
curl http://localhost:8083/actuator/health
```

Override remote locations or timeouts when needed:

```shell
INVENTORY_SERVICE_URL=http://inventory-host:8082 \
PAYMENT_SERVICE_URL=http://payment-host:8083 \
FEIGN_CONNECT_TIMEOUT_MS=2000 \
FEIGN_READ_TIMEOUT_MS=5000 \
./mvnw -pl services/order-service spring-boot:run
```

## Reproducible cURL Scenarios

Create stock:

```shell
curl -X POST http://localhost:8082/api/inventory \
  -H 'Content-Type: application/json' \
  -d '{"productId":"d3070001-0000-4000-8000-000000000001","initialQuantity":10}'
```

Process a successful order:

```shell
curl -X POST http://localhost:8081/api/orders \
  -H 'Content-Type: application/json' \
  -d '{"customerId":"c3070001-0000-4000-8000-000000000001","items":[{"productId":"d3070001-0000-4000-8000-000000000001","quantity":3,"unitPrice":12.50}],"currency":"USD","paymentMethod":"MOCK","simulatePaymentFailure":false}'
```

Create a second inventory item and force deterministic payment failure. Its reservation is released and the failed payment remains queryable:

```shell
curl -X POST http://localhost:8082/api/inventory \
  -H 'Content-Type: application/json' \
  -d '{"productId":"d3070003-0000-4000-8000-000000000003","initialQuantity":7}'

curl -X POST http://localhost:8081/api/orders \
  -H 'Content-Type: application/json' \
  -d '{"customerId":"c3070003-0000-4000-8000-000000000003","items":[{"productId":"d3070003-0000-4000-8000-000000000003","quantity":2,"unitPrice":15.00}],"currency":"USD","paymentMethod":"MOCK","simulatePaymentFailure":true}'
```

The `409` Problem Detail response includes `orderId`. Use it to inspect the final order and payment audit record:

```shell
curl http://localhost:8081/api/orders/ORDER_ID
curl http://localhost:8083/api/payments/order/ORDER_ID
```

## Testing

Run the entire reactor:

```shell
./mvnw test
```

The Phase 3 tests cover successful single- and multi-product orders, repeated product aggregation, inventory rejection and partial compensation, payment rejection, unavailable services, payment timeout, invalid remote data, commit failure after payment, compensation failure, checkpoint persistence, prevention of manual confirmation, real Feign contract mapping with WireMock, Flyway migration validation, and Phase 2 regression behavior. Testcontainers supplies real PostgreSQL databases for persistence and migration tests when Docker is available.

## Limitations and Future Work

- Workflow checkpoints enable investigation, not automatic crash recovery.
- Requests do not yet carry distributed idempotency keys.
- A timeout or lost response can leave remote and local knowledge inconsistent.
- There is no reconciliation worker for incomplete workflows.
- Basic compensation is synchronous and can itself fail.
- There is no circuit breaker, backoff policy, service discovery, gateway, tracing, security, or centralized logging.
- The mock payment failure flag is a testing contract, not a production payment design.
- Client-supplied prices remain intentionally untrusted training input.

Later phases should introduce idempotent remote commands, reconciliation, an outbox/event mechanism, Saga recovery, resilience controls, and observability before treating this workflow as production-grade.
