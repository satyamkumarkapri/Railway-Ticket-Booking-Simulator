# Modular Monolith System Architecture, Security & Concurrency

## 1. Bounded Contexts & Module Ownership

| Bounded Context | Primary Packages | Public Contracts | Owned Tables |
|---|---|---|---|
| **Booking** | `com.railway.domain.model.Booking`, `com.railway.service.BookingService`, `com.railway.infrastructure.transaction.TransactionalBookingOrchestrator` | `BookingRepository`, `BookingService` | `bookings`, `booking_seats`, `tickets` |
| **Train Management** | `com.railway.domain.model.Train`, `com.railway.service.TrainService`, `com.railway.service.PassengerService` | `TrainRepository`, `PassengerRepository`, `TrainService`, `PassengerService` | `stations`, `trains`, `train_routes`, `train_base_fares`, `coaches`, `passengers` |
| **Seat Inventory** | `com.railway.allocator.*`, `com.railway.infrastructure.locking.*` | `SeatAllocator`, `SeatInventoryRepository` | `seats` |
| **Pricing** | `com.railway.payment.pricing.*` | `FareCalculationService`, `PricingService`, `FareCalculator` | *(Stateless domain rules)* |
| **Payment** | `com.railway.payment.payment.*`, `com.railway.payment.idempotency.*`, `com.railway.payment.circuitbreaker.*`, `com.railway.payment.retry.*` | `PaymentService`, `PaymentRepository`, `IdempotencyStore` | `payments`, `idempotency_records`, `transactions` |
| **Refund** | `com.railway.payment.refund.*` | `RefundService`, `RefundRepository` | `refunds` |
| **Notification / Outbox** | `com.railway.payment.outbox.*`, `com.railway.infrastructure.outbox.*`, `com.railway.infrastructure.messaging.*` | `OutboxPublisher`, `OutboxRepository`, `EventConsumer` | `outbox_events`, `processed_events` |
| **Reporting & Observability** | `com.railway.infrastructure.reporting.*`, `com.railway.infrastructure.monitoring.*`, `com.railway.infrastructure.security.*` | `ReportExportImportService`, `RailwayMetrics`, `RailwayHealthIndicator` | `audit_logs` |

## 2. Dependency Direction & Anti-Corruption Layers

- **Strict Inward Dependency Rule (enforced by `ArchitectureBoundaryTest` via ArchUnit):**
  `Domain (com.railway.domain.., com.railway.payment.domain..)` ← `Application Services (com.railway.service.., com.railway.payment..)` ← `Infrastructure Adapters (com.railway.infrastructure..)`
- **Anti-Corruption Layers:**
  - `Part1FareCalculatorAdapter` translates Part 1's `(Train, TravelClass, int)` vocabulary into Part 2's `FareRequest` / `FareBreakdown`.
  - `Jpa*RepositoryAdapter` + `*Mapper` translate relational `*Entity` persistence rows to pure domain aggregates without leaking Hibernate proxies or `@Entity` classes into domain or API layers.
  - `NotificationDispatcher` translates internal `OutboxEvent` records into outbound `NotificationMessage` DTOs.

## 3. Safe Mutable State Classification

Every field in concurrent infrastructure components (`BoundedAsyncExecutor`, `BackgroundAuditAndNotificationWorker`, `DurableOutboxService`, `RailwayMetrics`, `ConcurrencyPrimitivesShowcase`, `JavaMemoryModelShowcase`) is classified using `@MutableStateClassification`:
1. `IMMUTABLE` (`final` immutable objects or thread-safe concurrent primitives like `AtomicInteger`, `ConcurrentHashMap`, `BlockingQueue`)
2. `THREAD_CONFINED` (`ThreadLocal` buffers, `CorrelationContext` MDC)
3. `GUARDED_BY_LOCK` (`synchronized` monitor, `ReentrantLock`, or `volatile` happens-before)

Verified automatically by `ThreadSafetyAndJmmTest#allSharedFieldsInConcurrentInfrastructureClassesAreClassified`.

## 4. Security Boundaries

- **Parameterized SQL & JPA**: All queries use Spring Data JPA / JPQL named parameters (`:param`) or JDBC `PreparedStatement`; zero string-concatenated SQL.
- **Environment-based Secrets**: `DB_PASSWORD`, `RAILWAY_ADMIN_PASSWORD`, `RAILWAY_OPERATOR_PASSWORD` are injected via environment variables (`application.yml` / `.env.example`), never hardcoded in Java source.
- **RBAC (`SecurityConfig`)**:
  - Public: `/actuator/health`, `/actuator/info`, `GET /api/v1/trains/**`
  - `PASSENGER` / `OPERATOR` / `ADMIN`: `/api/v1/bookings/**`
  - `OPERATOR` / `ADMIN`: `/api/v1/reports/**`, `GET /api/v1/bookings`
  - `ADMIN` only: `/actuator/**` (metrics/env), `/api/v1/metrics/summary`
- **PII Protection (`PiiMaskingUtil`)**: Mobile numbers and passenger names are masked in exported reports and never logged in plaintext; payment instruments remain masked descriptors (`VISA-4242`, `alice@upi`).
