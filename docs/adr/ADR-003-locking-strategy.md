# ADR-003: Optimistic Locking vs. Pessimistic Locking vs. Atomic CAS

- **Status:** Accepted
- **Context:** Concurrent users frequently contend for the same railway seat or payment/booking record.
- **Problem:** Choose locking strategies for different contention profiles.
- **Decision:** Use a **hybrid strategy**:
  - **Atomic SQL CAS (`UPDATE seats SET status = ... WHERE seat_pk = ? AND status = 'AVAILABLE'`)** and **Pessimistic Row Locking (`SELECT ... FOR UPDATE`)** for hot seat allocation contention (`PessimisticSeatAllocatorService`, `AtomicSeatAllocatorService`).
  - **Optimistic Locking (`@Version`)** for lower-contention aggregate updates (`BookingEntity`, `PaymentEntity`, `RefundEntity`, `PassengerEntity`) and bounded-retry seat booking (`OptimisticSeatAllocatorService`).
- **Alternatives Considered:** Pure Optimistic Locking everywhere; Pure Pessimistic Locking everywhere.
- **Rejected Alternative:** Pure Optimistic Locking on Tatkal-like hot seat contention.
- **Reason for Rejection:** Under 10+ simultaneous threads targeting the same seat, optimistic locking causes excessive transaction aborts and retry storms, whereas `FOR UPDATE` or single-statement CAS resolves contention deterministically in one round-trip.
- **Cost and Trade-offs:** Pessimistic locks hold row locks for the duration of a short transaction; transactions must never span external network calls (payment gateway).
- **Consequences:** Zero double-bookings even under 12-thread contention (`PostgresConcurrencyAndLockingTest`), plus clean `@Version` conflict detection.
