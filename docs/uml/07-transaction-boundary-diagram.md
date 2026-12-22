# 7. Transaction Boundary Diagram

```mermaid
flowchart LR
    subgraph TX1["TX 1: Seat Reservation & Pending Booking"]
        A1["Validate BookingRequest"] --> A2["Lock Seats (FOR UPDATE / CAS)"]
        A2 --> A3["Save Booking (PENDING) + booking_seats"]
        A3 --> A4["Insert OutboxEvent (BOOKING_CREATED)"]
    end

    subgraph NoTX["External Network Call (NO DB Transaction / NO Locks Held)"]
        B1["IdempotencyStore.reserve (REQUIRES_NEW)"] --> B2["ResilientPaymentGatewayProxy -> CircuitBreaker -> Gateway"]
    end

    subgraph TX2["TX 2: Finalization or Compensation"]
        C1{"Gateway Outcome?"}
        C1 -->|SUCCESS| C2["Confirm Booking + Issue Ticket + Ledger + Outbox"]
        C1 -->|FAILED| C3["Mark Booking FAILED + Release Seats + Outbox"]
        C1 -->|UNKNOWN| C4["Keep PENDING + Retain Seats for Reconciliation"]
    end

    TX1 -->|Commit| NoTX --> TX2
```
