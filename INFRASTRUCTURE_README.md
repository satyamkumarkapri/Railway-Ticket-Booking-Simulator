# Railway Ticket Booking Simulator — Part 3
## Database Persistence, Concurrency, Transaction Management & System Architecture

> Complete Java 21 / Spring Boot 3.5 / PostgreSQL / Flyway infrastructure module integrating directly with **Part 1** (`Booking`, `Train`, `Seat`, `Passenger`, `Ticket`, `Money`, `PNR`, `BookingId`) and **Part 2** (`Payment`, `Refund`, `OutboxEvent`, `OutboxPublisher`, `IdempotencyStore`, `PaymentService`, `RefundService`, `BookingPaymentSaga`) without duplicating domain models.

---

## 1. Architecture & Module Overview

- **Persistence & Migrations** (`db/migration/`, `db/schema.sql`, `db/sample-data.sql`, `com.railway.infrastructure.persistence.*`):
  - 15+ PostgreSQL tables (`stations`, `passengers`, `trains`, `train_base_fares`, `train_routes`, `coaches`, `seats`, `bookings`, `booking_seats`, `tickets`, `payments`, `refunds`, `transactions`, `outbox_events`, `processed_events`, `idempotency_records`, `audit_logs`).
  - All money columns use `BIGINT` minor units (paise). Zero `FLOAT`/`DOUBLE` monetary columns.
  - Repository adapters (`Jpa*RepositoryAdapter`, `JpaIdempotencyStore`, `JpaSeatInventoryAdapter`, `JpaTransactionHistoryAdapter`) keep JPA entities encapsulated behind domain/application ports and DTOs.
- **Concurrency, Locking & Java Memory Model** (`com.railway.infrastructure.locking.*`, `com.railway.infrastructure.concurrency.*`):
  - **Pessimistic Locking**: `PessimisticSeatAllocatorService` (`SELECT ... FOR UPDATE`).
  - **Optimistic Locking**: `OptimisticSeatAllocatorService` (`@Version` + bounded retry/rejection).
  - **Atomic CAS Allocation**: `AtomicSeatAllocatorService` + `uq_booking_seats_active_seat_pg` / `active_allocation_key`.
  - **Safe Mutable State**: `@MutableStateClassification` (`IMMUTABLE`, `THREAD_CONFINED`, `GUARDED_BY_LOCK`) enforced by `ThreadSafetyAndJmmTest`.
  - **JMM & Safe Publication**: `JavaMemoryModelShowcase` (happens-before, volatile vs atomic, thread confinement, static initialization, volatile reference, final fields, synchronization).
  - **Bounded Async Processing**: `BoundedAsyncExecutor` (`ThreadPoolExecutor` + bounded `LinkedBlockingQueue` + `CallerRunsPolicy` + graceful `@PreDestroy`) & `BackgroundAuditAndNotificationWorker` (`ArrayBlockingQueue`).
- **Transaction Management & Isolation Anomalies** (`com.railway.infrastructure.transaction.*`, `com.railway.infrastructure.database.*`):
  - `TransactionalBookingOrchestrator`: atomic booking/cancellation transactions, forced rollback verification, read-only queries, and two-phase payment coordination (`TX1 -> external gateway outside TX -> TX2`).
  - `DatabaseIsolationDemoService`: real concurrent JDBC demonstrations of Dirty Read (PostgreSQL behavior), Non-Repeatable Read, Phantom Read, Lost Update, and Write Skew + non-`SERIALIZABLE` fixes.
- **Durable Transactional Outbox** (`com.railway.infrastructure.outbox.*`):
  - `DurableOutboxService` (`FOR UPDATE SKIP LOCKED` on PostgreSQL), `PersistentIdempotentEventConsumer` (`processed_events`), and simulated mid-batch crash recovery.
- **Reporting, Observability & Security** (`com.railway.infrastructure.reporting.*`, `monitoring.*`, `security.*`):
  - Schema-versioned CSV (`v1.0` & `v1.1` backward-compatible) and JSON daily summary export/import using `BufferedReader`, `BufferedWriter`, `InputStream`, `OutputStream`, `Files`, and `try-with-resources`.
  - Micrometer metrics (`RailwayMetrics` tracking all 8 required KPIs), `RailwayHealthIndicator`, `CorrelationIdFilter` (MDC), `SecurityConfig` (environment-based secrets & RBAC), and `PiiMaskingUtil`.

---

## 2. Documentation Index

- Aggregate Boundaries: [aggregate-boundaries.md](docs/architecture/aggregate-boundaries.md)
- Modular Monolith, Safe Mutable State & Security: [modular-monolith-and-security.md](docs/architecture/modular-monolith-and-security.md)
- Capacity Estimation (50x Load) & Scaling Plan: [capacity-estimation.md](docs/capacity-estimation/capacity-estimation.md)
- UML & Sequence Diagrams (10 diagrams): `docs/uml/01..10-*.md`
- Architecture Decision Records (12 ADRs): `docs/adr/ADR-001..012-*.md`
- CI Pipeline: [.github/workflows/ci.yml](.github/workflows/ci.yml)

---

## 3. Exact Commands: PostgreSQL, Migrations, Build, Test & Run

### Start Local PostgreSQL via Docker Compose
```bash
# 1. Copy environment template and set strong passwords
cp .env.example .env

# 2. Start PostgreSQL 16 (automatically runs db/schema.sql and db/sample-data.sql on fresh volume)
docker compose up -d postgres

# 3. Verify PostgreSQL health
docker compose ps
```

### Apply Flyway Migrations Manually (Optional — Spring Boot also runs Flyway automatically on startup)
```bash
# Against local PostgreSQL using environment variables
export DB_HOST=localhost DB_PORT=5432 DB_NAME=railway_booking DB_USER=railway_app DB_PASSWORD=<your_password>
psql "postgresql://${DB_USER}:${DB_PASSWORD}@${DB_HOST}:${DB_PORT}/${DB_NAME}" -f db/schema.sql
psql "postgresql://${DB_USER}:${DB_PASSWORD}@${DB_HOST}:${DB_PORT}/${DB_NAME}" -f db/sample-data.sql
```

### Build & Run All Automated Tests (Part 1 + Part 2 + Part 3 Real PostgreSQL + ArchUnit)
```bash
# Windows (with Maven Wrapper distribution or mvn on PATH)
mvn clean test
```

### Run Interactive Infrastructure Test Console (14-option CLI)
```bash
# Option A: Using PostgreSQL profile (requires Postgres running and DB_PASSWORD set)
mvn exec:java -Pinfrastructure -Dspring.profiles.active=postgres

# Option B: Using H2 PostgreSQL-compatibility in-memory profile (zero external setup)
mvn exec:java -Pinfrastructure -Dspring.profiles.active=h2
```

### Start the Spring Boot Web / Actuator Server
```bash
# PostgreSQL profile
mvn spring-boot:run -Dspring-boot.run.profiles=postgres

# H2 in-memory profile
mvn spring-boot:run -Dspring-boot.run.profiles=h2
```

### Run Part 1 and Part 2 Consoles (Unchanged)
```bash
mvn exec:java
mvn exec:java -Ppayment
```
