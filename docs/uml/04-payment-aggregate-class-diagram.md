# 4. Payment Aggregate Class Diagram

```mermaid
classDiagram
    class Payment {
        <<Aggregate Root>>
        -PaymentId paymentId
        -BookingId bookingId
        -Money amount
        -Money refundedAmount
        -PaymentMethod paymentMethod
        -IdempotencyKey idempotencyKey
        -TransactionReference transactionReference
        -PaymentStatus status
        +initiate(...) Payment
        +rehydrate(...) Payment
        +markProcessing(TransactionReference, Instant) void
        +markSuccess(TransactionReference, Instant) void
        +markFailed(String, TransactionReference, Instant) void
        +markUnknown(String, TransactionReference, Instant) void
        +applyRefund(Money, Instant) void
    }
    class Refund {
        <<Aggregate Root>>
        -RefundId refundId
        -PaymentId paymentId
        -BookingId bookingId
        -Money grossRequestedAmount
        -Money cancellationCharge
        -Money netRefundAmount
        -RefundStatus status
    }
    class PaymentRepository {
        <<Port>>
        +save(Payment) Payment
        +findById(PaymentId) Optional~Payment~
        +findByIdempotencyKey(IdempotencyKey) Optional~Payment~
    }
    class IdempotencyStore {
        <<Port>>
        +reserve(IdempotencyKey, String, Instant) ReservationOutcome
        +markCompleted(IdempotencyKey, String, Instant) void
    }
    class JpaPaymentRepositoryAdapter
    class JpaIdempotencyStore

    Payment "1" <-- "*" Refund : references
    PaymentRepository <|.. JpaPaymentRepositoryAdapter
    IdempotencyStore <|.. JpaIdempotencyStore
```
