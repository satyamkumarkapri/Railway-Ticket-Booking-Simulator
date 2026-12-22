# 9. Modular Monolith Architecture Diagram

```mermaid
flowchart TB
    subgraph Adapters["Inbound & Outbound Infrastructure Adapters (com.railway.infrastructure)"]
        REST["REST Controller + Spring Security"]
        Console["InfrastructureConsoleApp"]
        JPA["JPA Repositories & Mappers"]
        Locking["Optimistic / Pessimistic / Atomic Locking"]
        Outbox["Durable Outbox & Async Executors"]
        Reports["CSV / JSON Report Adapters"]
    end

    subgraph Application["Application & Integration Layer"]
        BookingApp["BookingService / TrainService / PassengerService"]
        PaymentApp["PaymentService / RefundService / BookingPaymentSaga"]
        ACL["Part1FareCalculatorAdapter (ACL)"]
    end

    subgraph Domain["Pure Domain Core (Zero Spring / Zero JPA)"]
        Domain1["Part 1 Domain: Booking, Train, Seat, Passenger, Money, PNR"]
        Domain2["Part 2 Domain: Payment, Refund, FareBreakdown, Failure Taxonomy"]
        Ports["Repository & Store Ports"]
    end

    Adapters --> Application
    Adapters --> Ports
    Application --> Domain
    Application --> Ports
```
