# 1. Complete System Component Diagram

```mermaid
flowchart TB
    Client["Console / REST Client / Actuator"]
    Security["SecurityConfig (RBAC) + CorrelationIdFilter (MDC)"]
    API["InfrastructureController (/api/v1)"]
    Console["InfrastructureConsoleApp / RailwayConsoleApp / PaymentConsoleApp"]

    subgraph Monolith["Modular Monolith (Spring Boot 3.5 / Java 21)"]
        BookingMod["Booking Context\n(BookingService, TransactionalBookingOrchestrator)"]
        TrainMod["Train & Passenger Context\n(TrainService, PassengerService)"]
        SeatMod["Seat Inventory & Locking\n(SeatAllocator, Pessimistic/Optimistic/AtomicCAS)"]
        PricingMod["Pricing Context\n(FareCalculationService, DiscountService, Part1FareCalculatorAdapter)"]
        PaymentMod["Payment & Refund Context\n(DefaultPaymentService, DefaultRefundService, CircuitBreaker, RetryExecutor)"]
        OutboxMod["Outbox & Messaging\n(DurableOutboxService, PersistentIdempotentEventConsumer, NotificationDispatcher)"]
        ReportMod["Reporting & Observability\n(ReportExportImportService, RailwayMetrics, RailwayHealthIndicator)"]
    end

    subgraph Persistence["Persistence Adapters (JPA + JDBC + HikariCP)"]
        Repos["Jpa*RepositoryAdapter & JpaIdempotencyStore"]
        Flyway["Flyway Migrations (V1, V2)"]
        PG[("PostgreSQL 16/18\n(17 tables, BIGINT paise)")]
    end

    Client --> Security --> API
    Console --> BookingMod
    API --> BookingMod
    API --> TrainMod
    API --> ReportMod
    BookingMod --> SeatMod
    BookingMod --> PricingMod
    BookingMod --> PaymentMod
    BookingMod --> OutboxMod
    PaymentMod --> OutboxMod
    BookingMod --> Repos
    TrainMod --> Repos
    SeatMod --> Repos
    PaymentMod --> Repos
    OutboxMod --> Repos
    Repos --> PG
    Flyway --> PG
```
