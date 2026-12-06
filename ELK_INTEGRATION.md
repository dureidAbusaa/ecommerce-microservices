# ELK integration & log correlation (Phase 7 – application code only)

Docker Compose, Elasticsearch, Logstash pipelines and Kibana are untouched (owned by you).

## What changed
| Area | Change |
|---|---|
| New module `services/platform-logging` | Shared `logback-spring.xml`, `CorrelationContext` (MDC keys, validation, restoring scopes), `CorrelationIdFilter` (servlet), `ContextPropagatingTaskDecorator`, auto-configuration. Pins `logstash-logback-encoder` **9.0** in one place; every service gets it transitively (gateway/discovery directly, order/inventory/payment via `platform-messaging`). The earlier order-only `logback-spring.xml` and the versionless Logstash dependencies in the poms were removed. |
| Logging | Console (human readable, shows `[cid=…]`) + `LogstashTcpSocketAppender` emitting JSON with `service` and all MDC fields (`correlationId, orderId, sagaId, operationId, messageId`). Destination: `logging.logstash.destination` / env `LOGGING_LOGSTASH_DESTINATION` (default `localhost:5000`). Disable with Spring profile `no-logstash`. |
| HTTP (servlet services) | `X-Correlation-ID` accepted only if `[A-Za-z0-9][A-Za-z0-9._-]{7,63}`, otherwise a UUID is generated; echoed in the response; MDC always restored in `finally`. |
| Async boundaries | `TaskDecorator` bean copies the MDC into `@Async`/Spring task executors and restores the worker's context afterwards. |
| Feign (order-service) | `RequestInterceptor` in `FeignClientConfig` forwards the current id to inventory/payment (also on recovery/reconciliation threads, which set the MDC first). Resilience4j bulkheads/retries are synchronous, so no thread hand-off needed. |
| API Gateway (reactive) | `RequestLoggingFilter` validates/creates the id, forwards it downstream, sets it once on the response (`beforeCommit`, no duplicates), stores it in the **Reactor Context**, and opens the MDC only around the log statement (never left on event-loop threads). |
| RabbitMQ | `EnvelopeFactory` now takes an explicit `correlationId` (kept on every command/reply); `OutboxPublisher` binds the MDC per message and sets AMQP header/property `X-Correlation-ID`, `correlationId`, `messageId`; all three listeners bind the MDC from the envelope (`MessageContext`). |
| Persistence | Migration **order V7** adds `order_workflows.correlation_id` (back-filled with `saga_id`). The request's id (when a UUID) is stored at order creation; the outbox payload also stores it. Saga recovery, reconciliation, retries and compensation read it from the workflow, so scheduler threads keep the original identity. Non-UUID client ids still appear in HTTP-side logs; the saga then uses its `sagaId`. |
| Business logs | Existing key=value logs (order/saga/inventory/payment/outbox) now automatically carry `correlationId`, `orderId`, `sagaId`, `operationId`, `messageId` as JSON fields. Outbox publish logs gained `orderId/exchange/routingKey`. No payloads, card data or payment credentials are logged (payloads are only stored in the DB inbox/outbox). |
No business behavior changed.

## Tests (all green: `./mvnw test`)
- `CorrelationPropagationTest` (platform-logging): validation of safe/unsafe ids, filter set/echo/cleanup incl. exception path, scope restore, TaskDecorator propagation **and no leakage into reused threads**.
- `RequestLoggingFilterTest` (gateway): forwarded header, Reactor Context value, response echo, malicious header replaced, concurrent requests isolated, nothing left in MDC.
- `OutboxCorrelationTest` (messaging): correlation id survives replies/re-sends, legacy fallback, `MessageContext` restore.
- `SagaCorrelationTest` (order): commands carry the persisted workflow correlation id with an empty MDC (recovery thread); Feign interceptor forwards/omits correctly.
- Existing suites unchanged and passing (order 37, inventory 11, payment 10, plus new ones).
Live check (real services): one `X-Correlation-ID` produced identical `cid` in gateway → order → inventory → payment → order logs; a bad header was replaced; after killing payment and dropping its command, the **recovery pass log and the re-sent command in payment carried the same cid**.

## Remaining limitations
- Only UUID-shaped correlation ids are persisted on the workflow (column type `UUID`); other valid tokens stay HTTP-log-only.
- `orderId` is in the MDC for message handling, sync workflow and saga recovery, but not for plain `GET /api/orders/{id}` requests (it is in the message text where logged).
- Log shipping is fire-and-forget over TCP (ring buffer; drops if Logstash is down for long). No `logstash.conf` changes were made — it must accept `json_lines` on the configured port.
- `mvnw package` without `clean` can leave a stale `target/classes/logback-spring.xml` from the removed order-service file (one was deleted locally; run `./mvnw clean package` once).
- No tracing/metrics (out of scope).

## Manual verification
1. Start your ELK stack, then services as in README (optionally `LOGGING_LOGSTASH_DESTINATION=host:5000`).
2. `curl -i -XPOST localhost:8090/api/orders -H 'X-Correlation-ID: demo-corr-0001' …` → response header echoes the id.
3. Kibana: filter `correlationId` (UUID ids) or `orderId` — expect events from `api-gateway, order-service, inventory-service, payment-service`. For a non-UUID id, search the same value on gateway/order HTTP lines.
4. Stop payment-service, submit an order, wait > 30 s: the `Saga recovery pass` WARN keeps the original `correlationId`.
5. Poison message test: publish garbage to `inventory.commands`; the listener retry logs then DLQ depth increments.
6. Console-only run: `--spring.profiles.active=no-logstash`.
