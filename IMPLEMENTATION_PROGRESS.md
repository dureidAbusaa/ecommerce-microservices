# Implementation progress / handover

## Completed
- Phases 1–4 verified running: 5 apps register in Eureka, gateway routes `lb://`, Feign via LoadBalancer, Flyway on 3 PostgreSQL DBs.
- Fixed Codex leftovers: Boot 4 `EntityScan` import (build was broken); V4 order migration (PK/NOT NULL ordering);
  idempotency `char(64)` mapping; Feign test config keys (`contextId`); Rabbit direct-exchange bindings (were patterns → unroutable);
  Jackson null-primitive 400 on omitted booleans; optimistic-lock staleness (`saveAndFlush`).
- Phase 5: Resilience4j (CB/bulkhead/safe retries/timeouts), persistent idempotency (orders, reserve, payment, refund),
  persistent saga + compensation + recovery + reconciliation, row locks, short transactions. See PHASE_5.md.
- Phase 6: RabbitMQ topology, versioned envelope, outbox/inbox, confirms, retries, DLQs, async default, 202 Accepted,
  mode exclusivity. See PHASE_6.md.
- Docs: README, PHASE_5/6, ELK_READINESS. **Phase 7 (ELK) intentionally not implemented.**
- New migrations (additive): order V4 (fixed), V5, V6; inventory V3; payment V3.

## Test results (2026-12-06)
- `./mvnw test`: all modules green — order 34, inventory 11, payment 10 tests (incl. Testcontainers PostgreSQL, WireMock,
  16-thread reservation concurrency, 24 concurrent duplicate payments, saga state machine).
- Manual E2E on real RabbitMQ/PostgreSQL/Eureka: happy path; idempotent replay (202 + `Idempotent-Replay`); key reuse 422;
  insufficient stock → CANCELLED; payment decline → released + CANCELLED; 25 concurrent orders vs stock 8 → exactly 8 CONFIRMED,
  stock 0/reserved 0; duplicate messageId and duplicate operationId → single effect; release-before-reserve tombstone;
  poison/unknown messages → DLQ; RabbitMQ down during POST → 202 then processed after restart; lost payment command → recovered by
  saga recovery; payment ≤1 per order; gateway route; synchronous mode (201, replay no-op, reconcile leaves sync orders alone).

## Blockers / caveats
- None blocking. Local port 8080 is occupied on the dev machine; run the gateway with `GATEWAY_PORT=8090`.
- Two dev orders (`SYNCHRONOUS`, `RESERVING_INVENTORY`) were orphaned by a crashed sync run during debugging; sync mode has no auto-recovery.
- No automated test runs the full multi-service RabbitMQ saga in CI (verified manually; see above). Next step suggestion: a
  Testcontainers RabbitMQ+Postgres compose-style test, then Phase 7 (ELK) by the owner using ELK_READINESS.md.
