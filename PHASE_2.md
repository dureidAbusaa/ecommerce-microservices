# Phase 2 — Independent Core Microservices

Phase 2 implements Order, Inventory, and Payment as independently deployable Spring Boot services. Each owns a PostgreSQL database, exposes a REST API, and has no network or database dependency on another service.

## Technology and preserved Phase 1 configuration

- Java 21, Spring Boot 4.2.0, Maven Wrapper
- PostgreSQL 17, Flyway, Spring Data JPA/Hibernate with `ddl-auto: validate`
- Actuator health/info endpoints and springdoc OpenAPI/Swagger UI
- Existing ports: Order `8081`/DB `5433`, Inventory `8082`/DB `5434`, Payment `8083`/DB `5435`
- Existing environment-variable overrides and Docker Compose database volumes

springdoc was updated from 2.8.13 to 3.2.1 because springdoc 3.x is the compatible line for Spring Boot 4.x.

## Architecture

Each service uses the same pragmatic Clean Architecture boundaries:

- `domain`: framework-free models, enums, business exceptions, and repository contracts.
- `application`: transactional use-case orchestration and application ports. It coordinates domain objects but does not contain their state rules.
- `infrastructure`: JPA entities, Spring Data repositories, repository adapters, persistence mappers, and the mock payment processor.
- `presentation`: controllers, validated request/response records, and centralized `ProblemDetail` exception handling.

Dependencies point inward. Controllers depend on application services; application services depend on domain contracts; infrastructure implements those contracts. Domain repository interfaces deliberately do **not** extend `JpaRepository`: persistence is an adapter, not part of the business model.

### Domain models versus JPA entities

Domain models are separate from JPA entities so business rules can be tested without Spring or a database and are not weakened by Hibernate requirements such as no-argument constructors, mutable collections, proxies, or setters. Dedicated mappers translate in both directions. Static `reconstitute` factories preserve IDs, timestamps, statuses, and inventory versions rather than invoking new-object defaults.

This is a rich domain model: `Order.confirm`, `Inventory.reserve`, and `Payment.refund` enforce their own transitions. An anemic model would expose setters and leave these rules scattered across services. DTO validation rejects malformed requests early; domain validation remains mandatory because a domain object may also be created by tests, messaging, or a future adapter. SQL constraints provide a final integrity boundary.

## Order Service

`Order` is the aggregate root and exclusively owns `OrderItem` values. New orders are pending, non-empty, and compute totals with `BigDecimal`. Only pending orders can be confirmed or cancelled. Cancellation is a state change; no delete API exists. JPA loads item collections with entity graphs to avoid N+1 queries.

The Phase 2 create request accepts `unitPrice`. This is only a testing bridge. A production client price is untrusted and must be resolved/verified by a future Product/Pricing integration.

Database schema:

- `orders`: UUID PK, customer/status/time fields, customer and timestamp indexes.
- `order_items`: UUID PK, FK to `orders`, positive quantity, non-negative `NUMERIC(19,2)` price, product/order indexes. Aggregate deletion cascades at the database/JPA level, although the public API never deletes orders.

Endpoints:

| Method | Path | Purpose |
|---|---|---|
| POST | `/api/orders` | Create a pending order |
| GET | `/api/orders` | List orders |
| GET | `/api/orders/{id}` | Get an order aggregate |
| GET | `/api/orders/customer/{customerId}` | List customer orders |
| PATCH | `/api/orders/{id}/confirm` | Confirm a pending order |
| PATCH | `/api/orders/{id}/cancel` | Cancel a pending order |

## Inventory Service

Each product has one inventory record. Reservations atomically move units from available to reserved. Release restores available units; commit consumes reserved units. A reservation can transition only once. Restocking increases available units.

The inventory entity uses JPA `@Version`; the version is retained by the domain mapper. Concurrent stale updates fail with HTTP 409. Inventory and reservation writes share one application-level local transaction, so either both persist or both roll back.

Database schema:

- `inventory`: UUID PK, unique product ID, non-negative quantity checks, `TIMESTAMPTZ`, and non-negative version.
- `reservations`: UUID PK, local FK to inventory, external order UUID as a plain value (never a cross-service FK), positive quantity, status checks, and lookup indexes.

Endpoints:

| Method | Path | Purpose |
|---|---|---|
| POST | `/api/inventory` | Create unique product inventory |
| GET | `/api/inventory` | List inventory |
| GET | `/api/inventory/{productId}` | Get stock by product |
| PATCH | `/api/inventory/{productId}/restock` | Add available stock |
| POST | `/api/inventory/reserve` | Reserve stock |
| POST | `/api/inventory/release` | Release by reservation ID |
| POST | `/api/inventory/commit` | Commit by reservation ID |

## Payment Service

Payments start pending and the deterministic `MockPaymentProcessor` returns success unless `simulateFailure` is `true`. Both outcomes create a stable reference derived from the payment UUID. Pending payments can become successful or failed; only successful payments can become refunded, and a second refund is rejected. Amounts must be positive and currency must be a real uppercase ISO 4217 tender code.

No endpoint or model accepts card numbers, CVVs, tokens, or credentials. `CREDIT_CARD` and `DEBIT_CARD` are labels only; all processing remains mock processing.

Database schema: `payments` has a UUID PK, order lookup index, positive `NUMERIC(19,2)` amount, currency/method/status constraints, unique non-null mock transaction references, and `TIMESTAMPTZ` audit fields. The order UUID is a plain value, not a cross-service FK.

Endpoints:

| Method | Path | Purpose |
|---|---|---|
| POST | `/api/payments` | Process deterministic mock payment |
| GET | `/api/payments/{id}` | Get a payment |
| GET | `/api/payments/order/{orderId}` | List order payments |
| POST | `/api/payments/{id}/refund` | Refund a successful payment |

## Transactions and errors

Mutating application use cases use local `@Transactional` boundaries; queries use read-only transactions. There are no distributed transactions. Controllers return 201 for creation, 200 for reads/actions, 400 for validation, 404 for missing resources, 409 for state/stock/concurrency/uniqueness conflicts, and sanitized 500 ProblemDetails for unexpected errors. Stack traces remain server-side.

## Run locally

Requirements: JDK 21 and Docker.

```shell
cp .env.example .env
docker compose up -d
./mvnw test
```

Run each service in a separate terminal:

```shell
./mvnw -pl services/order-service spring-boot:run
./mvnw -pl services/inventory-service spring-boot:run
./mvnw -pl services/payment-service spring-boot:run
```

Health: `http://localhost:8081/actuator/health`, `:8082/actuator/health`, `:8083/actuator/health`. Swagger UI uses the same ports at `/swagger-ui.html`; OpenAPI JSON is at `/v3/api-docs`.

## Example requests

```shell
curl -X POST http://localhost:8081/api/orders -H 'Content-Type: application/json' \
  -d '{"customerId":"11111111-1111-1111-1111-111111111111","items":[{"productId":"22222222-2222-2222-2222-222222222222","quantity":2,"unitPrice":19.95}]}'

curl -X POST http://localhost:8082/api/inventory -H 'Content-Type: application/json' \
  -d '{"productId":"22222222-2222-2222-2222-222222222222","initialQuantity":20}'

curl -X POST http://localhost:8082/api/inventory/reserve -H 'Content-Type: application/json' \
  -d '{"productId":"22222222-2222-2222-2222-222222222222","orderId":"33333333-3333-3333-3333-333333333333","quantity":2}'

curl -X POST http://localhost:8083/api/payments -H 'Content-Type: application/json' \
  -d '{"orderId":"33333333-3333-3333-3333-333333333333","amount":39.90,"currency":"USD","paymentMethod":"MOCK","simulateFailure":false}'
```

Use returned IDs for order transitions, reservation release/commit, and payment refunds.

## Tests

Domain tests cover creation invariants, totals, transitions, reservation accounting, insufficient stock, repeated actions, version preservation, payment outcomes, and refunds. Standalone MVC tests verify invalid requests return ProblemDetail 400 responses. Docker-optional Testcontainers tests run every migration against PostgreSQL 17, validate Hibernate mappings, round-trip aggregates without regenerating state, and exercise stale-version optimistic locking. When Docker is unavailable, only the container tests skip.

## Decisions, trade-offs, and future work

- UUIDs are generated in domain factories for simple disconnected creation; production systems may prefer UUIDv7 for index locality.
- `Instant.now()` is direct for readability; injecting a clock is a useful later refinement for exact time tests.
- Optimistic locking favors normal low-contention inventory traffic; callers must retry safe conflicts. No distributed idempotency is included.
- Payment processing occurs synchronously inside the local transaction because the processor is in-memory. A real provider must be outside a long database transaction and use idempotent asynchronous coordination.
- Client-supplied prices, standalone order transitions, and `simulateFailure` are explicit Phase 2 training aids.
- No authentication, service discovery, gateway, inter-service calls, messaging, saga, resilience, tracing, ELK, or real payment integration is present. These remain Phase 3+ concerns.
