# ADR-006: Transaction Isolation Levels & Anomaly Prevention

- **Status:** Accepted
- **Context:** Different operations have different consistency requirements under concurrent PostgreSQL transactions.
- **Problem:** Prevent dirty reads, lost updates, and write skew without running every query at `SERIALIZABLE`.
- **Decision:** Default to PostgreSQL `READ COMMITTED` combined with targeted row locks (`SELECT ... FOR UPDATE`), atomic CAS updates, `@Version`, and partial unique indexes (`uq_booking_seats_active_seat_pg`). Reserve `REPEATABLE READ` / `SERIALIZABLE` only for multi-row snapshot invariants where parent-row locking is unavailable.
- **Alternatives Considered:** Setting global isolation level to `SERIALIZABLE`.
- **Rejected Alternative:** Global `SERIALIZABLE`.
- **Reason for Rejection:** Global `SERIALIZABLE` introduces predicate lock (`SIREAD`) overhead and frequent `40001` serialization failures requiring pervasive retry wrappers across read-heavy endpoints.
- **Cost and Trade-offs:** Developers must consciously guard multi-row check-then-act invariants (demonstrated in `DatabaseIsolationDemoService`).
- **Consequences:** Verified in real PostgreSQL by `TransactionalAndIsolationPostgresTest` (dirty read, non-repeatable read, phantom read, lost update, and write skew).
