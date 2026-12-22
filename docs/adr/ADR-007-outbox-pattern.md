# ADR-007: Transactional Outbox Pattern

- **Status:** Accepted
- **Context:** Domain mutations (confirming bookings, capturing payments, completing refunds) must reliably trigger downstream notifications and audit processing.
- **Problem:** Publishing events directly to in-memory listeners or external brokers inside/after a DB commit risks dual-write inconsistency (DB commits while publish fails, or publish fires before DB rolls back).
- **Decision:** Persist domain changes and `outbox_events` rows in the **same ACID database transaction** (`DurableOutboxService`), and relay asynchronously via `FOR UPDATE SKIP LOCKED` (PostgreSQL).
- **Alternatives Considered:** Two-Phase Commit (XA/2PC) or best-effort post-commit async firing.
- **Rejected Alternative:** Best-effort post-commit publishing and XA 2PC.
- **Reason for Rejection:** Post-commit publishing loses events on JVM crash; XA 2PC imposes severe latency and coordinator complexity.
- **Cost and Trade-offs:** Requires `outbox_events` table, scheduled relay worker, and dead-letter handling (`DEAD_LETTER` after `maxRetries`).
- **Consequences:** Committed events survive mid-batch crashes and recover automatically on restart (`OutboxPersistenceAndRecoveryTest`).
