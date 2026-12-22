# ADR-005: Fine-Grained Aggregate Boundaries

- **Status:** Accepted
- **Context:** A railway booking touches trains, seats, passengers, bookings, tickets, payments, and refunds.
- **Problem:** Avoid creating a single monolithic aggregate or overly large transaction locking `Train` -> `Booking` -> `Payment`.
- **Decision:** Partition into four distinct aggregates: `Booking`, `Train/Seat Inventory`, `Payment`, and `Refund` (detailed in `docs/architecture/aggregate-boundaries.md`).
- **Alternatives Considered:** Embedding `List<Booking>` or `Payment` inside `Train`.
- **Rejected Alternative:** Coarse `Train`-centric mega-aggregate.
- **Reason for Rejection:** Loading/locking an entire `Train` with all bookings would serialize unrelated passengers and cause severe memory & lock contention.
- **Cost and Trade-offs:** Cross-aggregate coordination uses explicit orchestrators (`TransactionalBookingOrchestrator`, `BookingPaymentSaga`) and durable outbox events rather than single-object graphs.
- **Consequences:** High concurrency across coaches and short-lived DB transactions.
