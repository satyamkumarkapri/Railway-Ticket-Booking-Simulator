# 5. Booking Sequence Diagram (Coordinated with External Payment)

```mermaid
sequenceDiagram
    actor Caller
    participant Orch as TransactionalBookingOrchestrator
    participant SeatJPA as SeatJpaRepository
    participant BookRepo as JpaBookingRepositoryAdapter
    participant Outbox as DurableOutboxService
    participant PaySvc as DefaultPaymentService
    participant Ledger as JpaTransactionHistoryAdapter

    Caller->>Orch: bookWithCoordinatedPayment(request)
    rect rgb(235, 245, 255)
        Note over Orch,Outbox: TX1 (Short ACID Transaction)
        Orch->>SeatJPA: findAvailableSeatsForUpdate(trainId, class)
        Orch->>BookRepo: save(PENDING booking + booking_seats)
        Orch->>Outbox: record(BOOKING_CREATED)
        Orch-->>Orch: Commit TX1 (releases DB locks)
    end
    Note over Orch,PaySvc: External Payment Gateway runs OUTSIDE any DB transaction
    Orch->>PaySvc: initiatePayment(PaymentRequest)
    PaySvc-->>Orch: Result.Success(PaymentResult)
    rect rgb(235, 255, 240)
        Note over Orch,Outbox: TX2 (Short ACID Transaction)
        Orch->>BookRepo: save(CONFIRMED booking + ticket)
        Orch->>Ledger: record(PAYMENT_CAPTURE)
        Orch->>Outbox: record(BOOKING_PAYMENT_CONFIRMED)
        Orch-->>Orch: Commit TX2
    end
    Orch-->>Caller: CoordinatedPaymentBookingOutcome(confirmed=true)
```
