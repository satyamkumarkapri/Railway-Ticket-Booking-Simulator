# Aggregate Boundaries (Domain-Driven Design)

This document defines the four core aggregates across Parts 1, 2, and 3 and justifies every boundary using the four DDD design questions.

---

## Summary Table

| Aggregate | Aggregate Root | Owned Entities / Value Objects | Local Invariants | Transaction Boundary | Repository Boundary |
|---|---|---|---|---|---|
| **Booking Aggregate** | `Booking` (`BookingId`) | `Ticket` (immutable snapshot), `booking_seats` link records, `PNR`, `Money` totalFare | Non-negative fare; `CONFIRMED` has >= 1 seat; `CANCELLED`/`FAILED` retain 0 active seats; unique `PNR`; no duplicate active seat per `(trainId, journeyDate, seatId)` | Single ACID DB transaction (`createBookingAtomically` / `cancelBookingAtomically`) | `BookingRepository` (`JpaBookingRepositoryAdapter`) |
| **Train / Seat Inventory Aggregate** | `Train` (`TrainId`) | `CoachEntity`, `Seat` (`SeatId`), `Route`, `RouteStop`, `train_base_fares` | Unique 4–6 digit `trainNumber`; `departureTime < arrivalTime`; distinct endpoints; unique `SeatId`s; non-negative base fares; valid seat state machine (`AVAILABLE -> RESERVED -> BOOKED -> AVAILABLE`) | Seat status transitions via row-level `SELECT ... FOR UPDATE`, `@Version`, or atomic CAS `UPDATE` | `TrainRepository` (`JpaTrainRepositoryAdapter`), `SeatInventoryRepository` |
| **Payment Aggregate** | `Payment` (`PaymentId`) | `IdempotencyKey`, `TransactionReference`, `Money` amount & `refundedAmount` | Strictly positive amount; `0 <= refundedAmount <= amount`; state machine `INITIATED -> PROCESSING -> SUCCESS/FAILED/UNKNOWN -> REFUND_PENDING -> REFUNDED`; unique `idempotencyKey` | Short ACID DB transactions **before** and **after** external gateway I/O (never hold DB locks over network calls) | `PaymentRepository` (`JpaPaymentRepositoryAdapter`), `JpaIdempotencyStore` |
| **Refund Aggregate** | `Refund` (`RefundId`) | `IdempotencyKey`, `Money` gross/charge/net | `cancellationCharge + netRefund == grossRequested`; cumulative refunds <= `payment.amount`; valid `RefundStatus` transitions | Single ACID DB transaction updating `Refund`, `Payment.refundedAmount`, `transactions` ledger, and `outbox_events` | `RefundRepository` (`JpaRefundRepositoryAdapter`) |

---

## Four-Question Boundary Justification

### 1. Booking Aggregate
1. **Which invariants must always hold together?** A `CONFIRMED` booking must hold >= 1 active seat, a unique `PNR`, and a non-negative `totalFare`; a `CANCELLED`/`FAILED` booking must retain 0 active seats.
2. **Which objects must change atomically?** `bookings`, `booking_seats`, `tickets`, and `outbox_events` (`BOOKING_CREATED` / `BOOKING_CANCELLED`).
3. **Which data can be updated independently?** Payment capture attempts, gateway retries, and refund disbursements belong to `Payment` and `Refund` aggregates; passenger profile updates belong to `Passenger`.
4. **Consequences for contention and scaling:** Keeping `Payment` and `Train` outside `Booking` allows bookings on the same train to proceed without serializing on one giant `Train`+`Booking`+`Payment` transaction.

### 2. Train / Seat Inventory Aggregate
1. **Which invariants must always hold together?** Route stop ordering, distinct source/destination, and physical seat membership (`Seat` belongs to one `Train` and `Coach`).
2. **Which objects must change atomically?** Each `Seat` row (`seats.status` + `@Version`) transitions atomically (`AVAILABLE -> RESERVED -> BOOKED -> AVAILABLE`) alongside `booking_seats.active_allocation_key`.
3. **Which data can be updated independently?** `Seat` availability changes per booking, while `Train` route/schedule metadata is effectively read-only during ticketing.
4. **Consequences for contention and scaling:** Fine-grained locking at the `seats` row level (`SELECT ... FOR UPDATE` / atomic CAS on `seat_pk`) avoids locking the entire `Train` row across all 28+ seats, maximizing concurrent throughput across different coaches/classes.

### 3. Payment Aggregate
1. **Which invariants must always hold together?** `refundedAmount <= amount`, `idempotencyKey` uniqueness + SHA-256 `requestFingerprint`, and valid `PaymentStatus` transitions.
2. **Which objects must change atomically?** `payments`, `idempotency_records`, `transactions` ledger, and `outbox_events` (`PAYMENT_INITIATED` / `PAYMENT_SUCCEEDED` / `PAYMENT_FAILED` / `PAYMENT_UNKNOWN`).
3. **Which data can be updated independently?** `Booking` confirmation/compensation executes via `BookingPaymentSaga` / `TransactionalBookingOrchestrator` in its own short transaction (`TX2`) rather than inside an open gateway call.
4. **Consequences for contention and scaling:** Decoupling `Payment` from `Booking` prevents slow external PSP latencies (100ms–5s) from exhausting HikariCP connections (`maximum-pool-size=20`) or blocking seat rows.

### 4. Refund Aggregate
1. **Which invariants must always hold together?** `cancellationCharge + netRefund == grossRequested`, and cumulative refund cap against the parent `Payment`.
2. **Which objects must change atomically?** `refunds`, `payments.refunded_amount_paise`, `transactions`, and `outbox_events` (`REFUND_REQUESTED` / `REFUND_COMPLETED`).
3. **Which data can be updated independently?** Multiple partial refunds on the same payment are serialized via `PaymentId` lock/version while unrelated bookings proceed concurrently.
4. **Consequences for contention and scaling:** Keeping `Refund` separate from `Payment` avoids bloating the `payments` table and preserves clear auditability for partial/reversal workflows.
