# Railway Ticket Booking Simulator

[![Java 21](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)](https://openjdk.org/projects/jdk/21/)
[![Maven Build](https://img.shields.io/badge/Maven-3.9+-C71A36?logo=apachemaven&logoColor=white)](pom.xml)
[![Railway Ticket Booking Simulator CI](https://github.com/satyamkumarkapri/Railway-Ticket-Booking-Simulator/actions/workflows/ci.yml/badge.svg)](https://github.com/satyamkumarkapri/Railway-Ticket-Booking-Simulator/actions/workflows/ci.yml)

> **Integrated Modular Monolith (Java 21 · Spring Boot 3.5 · PostgreSQL · Flyway · JUnit 5)**
> Combining **Part 1** (Core Domain & Booking Management), **Part 2** (Pricing, Payment Processing, Refunds & Resilience), and **Part 3** (PostgreSQL Persistence, Concurrency, Transactions, Outbox & Observability).

---

## Table of Contents
1. [Project Overview](#1-project-overview)
2. [Problem Statement & Objectives](#2-problem-statement--objectives)
3. [Key Features](#3-key-features)
4. [Three-Module Architecture & Team Responsibilities](#4-three-module-architecture--team-responsibilities)
5. [Technology Stack](#5-technology-stack)
6. [System Architecture & Folder Structure](#6-system-architecture--folder-structure)
7. [Core Domain Model & Object Invariants](#7-core-domain-model--object-invariants)
8. [Booking Lifecycle & Seat Allocation](#8-booking-lifecycle--seat-allocation)
9. [Fare Calculation & Discount Management](#9-fare-calculation--discount-management)
10. [Payment Processing & Refund Management](#10-payment-processing--refund-management)
11. [Failure Handling, Idempotency, Retry & Circuit Breaker](#11-failure-handling-idempotency-retry--circuit-breaker)
12. [Saga & Compensation](#12-saga--compensation)
13. [Database Architecture & Migrations](#13-database-architecture--migrations)
14. [Transaction Management, Concurrency & Java Memory Model](#14-transaction-management-concurrency--java-memory-model)
15. [Aggregate Boundaries & Outbox Pattern](#15-aggregate-boundaries--outbox-pattern)
16. [Design Patterns & SOLID Principles](#16-design-patterns--solid-principles)
17. [UML Diagrams](#17-uml-diagrams)
18. [Prerequisites, Installation & Database Setup](#18-prerequisites-installation--database-setup)
19. [Build, Test & Application Execution](#19-build-test--application-execution)
20. [Environment Configuration](#20-environment-configuration)
21. [Sample Application Workflow](#21-sample-application-workflow)
22. [API & Module Integration Contracts](#22-api--module-integration-contracts)
23. [Troubleshooting, Future Enhancements & Contributors](#23-troubleshooting-future-enhancements--contributors)

---

## 1. Project Overview

The **Railway Ticket Booking Simulator** is a production-style academic software engineering project demonstrating Domain-Driven Design (DDD), Design by Contract (DbC), resilient payment orchestration, ACID database persistence, and safe concurrency in Java 21.

Three independently developed modules share **one** core domain model (`com.railway.domain.*`), **one** Spring Boot modular monolith (`RailwayInfrastructureApplication`), **one** unified 19-option interactive console (`UnifiedRailwayConsoleApp`), and **one** PostgreSQL schema managed by Flyway.

---

## 2. Problem Statement & Objectives

### Problem Statement
Naive booking systems fail under real-world engineering constraints due to:
- **Primitive obsession**: raw `String` IDs swapped accidentally between bookings, trains, and seats.
- **Floating-point monetary drift**: `double`/`float` rounding errors (`0.1 + 0.2 != 0.3`) corrupting fares and refunds.
- **Double-booking race conditions**: concurrent threads/transactions allocating the same seat.
- **Unsafe payment retries**: blind retries causing duplicate charges or releasing seats on ambiguous timeouts.
- **Coupled architecture**: business logic entangled with console I/O or concrete database drivers.

### Project Objectives
- Enforce domain invariants and Design by Contract at compile time and runtime.
- Guarantee exact integer-paise monetary arithmetic (`long` paise, zero `FLOAT`/`DOUBLE`).
- Protect external payment calls with idempotency, bounded retries, circuit breakers, and sagas.
- Guarantee zero double-booking under concurrency using optimistic locking, pessimistic locking, and database constraints.
- Deliver a durable transactional outbox, Micrometer observability, Spring Security RBAC, and comprehensive automated tests.

---

## 3. Key Features

- **Train & Route Management**: View all trains, search by route or keyword, inspect multi-stop schedules, check class availability, and view coach-by-coach seat layouts (`[O]` Available, `[R]` Reserved, `[X]` Booked).
- **Booking & Seat Allocation**: Sequential and preference-based seat allocators (validated by a shared LSP contract test suite), unique 10-character PNR generation, booking history, and safe cancellation with seat release.
- **Fare & Discount Engine**: Distance/class/category pricing, GST, reservation & superfast charges, dynamic surge decorator, and Chain-of-Responsibility discounts (Student, Senior Citizen, Group 4+, Festival, Coupons) with stacking caps and non-negative floor.
- **Payments, Refunds & Resilience**: Masked-instrument payment processors (UPI, Credit/Debit Card, Net Banking, Wallet), simulated gateway with chaos/timeout support, SHA-256 idempotency, exponential-backoff retries, `CLOSED/OPEN/HALF_OPEN` circuit breaker, cancellation-slab refunds, and saga compensation.
- **PostgreSQL Persistence & Concurrency**: 15+ Flyway-migrated tables, JPA repository adapters, pessimistic (`SELECT ... FOR UPDATE`), optimistic (`@Version`), and atomic CAS locking, two-phase payment transaction coordination, durable `SKIP LOCKED` outbox, and idempotent event consumption.
- **Observability & Security**: Micrometer KPIs, Spring Boot Actuator health/metrics, correlation ID MDC filter, PII masking, and environment-driven RBAC.

---

## 4. Three-Module Architecture & Team Responsibilities

| Module | Owner Scope | Primary Packages |
|---|---|---|
| **Part 1 — Core Domain & Booking** | Domain entities, typed IDs, immutable `Money`, invariants, DbC, `SeatAllocator`, core booking/cancellation | `com.railway.domain.*`, `allocator`, `repository`, `service`, `validation`, `exception`, `config`, `ui.console` |
| **Part 2 — Pricing & Payment** | Fare strategies, discounts, payment processors, gateway simulator, idempotency, retry, circuit breaker, refunds, saga, outbox contract | `com.railway.payment.*` |
| **Part 3 — Infrastructure & Architecture** | Spring Boot wiring, PostgreSQL + Flyway, JPA adapters, locking, JMM/concurrency, transaction orchestrator, durable outbox, metrics, security, unified console | `com.railway.infrastructure.*`, `db/migration/` |

---

## 5. Technology Stack

- **Language**: Java 21 (Records, Sealed Interfaces, Pattern Matching, Switch Expressions, Streams, Optional)
- **Framework**: Spring Boot 3.5.14 (Data JPA, JDBC, Web, Actuator, Security, Validation)
- **Database & Migrations**: PostgreSQL 16 (production/Docker), H2 in PostgreSQL compatibility mode (zero-setup local profile), Flyway
- **Build & Observability**: Apache Maven (`-Xlint:all`), HikariCP, Micrometer, SLF4J + Logback
- **Testing**: JUnit 5, Mockito, Spring Boot Test, Spring Security Test, Testcontainers PostgreSQL, Embedded PostgreSQL (`zonky`), ArchUnit 1.3.0

---

## 6. System Architecture & Folder Structure

The project follows a **Modular Monolith** with strict inward dependency rules enforced by [ArchitectureBoundaryTest.java](src/test/java/com/railway/infrastructure/architecture/ArchitectureBoundaryTest.java):
- Domain layers (`com.railway.domain..`, `com.railway.payment.domain..`) have **zero** dependencies on Spring, JPA, Hibernate, or infrastructure.
- Core services and Part 2 depend only on repository/port abstractions; Part 3 injects JPA adapters inward via [RailwayInfrastructureConfiguration.java](src/main/java/com/railway/infrastructure/configuration/RailwayInfrastructureConfiguration.java).

```text
railway-ticket-booking-simulator/
├── db/
│   ├── migration/
│   │   ├── V1__initial_schema.sql          # Flyway DDL (15+ tables, BIGINT paise, constraints, indexes)
│   │   └── V2__seed_sample_data.sql        # Flyway seed data (stations, trains, routes, coaches, seats, passengers)
│   ├── schema.sql                          # Standalone PostgreSQL DDL reference (with partial unique index)
│   └── sample-data.sql                     # Standalone Docker Compose init seed script
├── docs/
│   ├── adr/                                # ADR-001 through ADR-012
│   ├── architecture/                       # Aggregate boundaries, modular monolith & security
│   ├── capacity-estimation/                # 50x load & scaling calculations
│   └── uml/                                # 10 Mermaid architecture, ER, class & sequence diagrams
├── src/
│   ├── main/
│   │   ├── java/com/railway/
│   │   │   ├── Main.java                   # Part 1 standalone console entry point
│   │   │   ├── domain/                     # Shared Entities, Value Objects, Sealed Typed IDs, Enums
│   │   │   ├── allocator/                  # SeatAllocator, SequentialSeatAllocator, PreferenceBasedSeatAllocator
│   │   │   ├── repository/                 # Repository ports + in-memory Part 1 implementations
│   │   │   ├── service/                    # BookingService, TrainService, PassengerService, FareCalculator
│   │   │   ├── validation/ & exception/    # DbC Contract, Validators, RailwayException hierarchy
│   │   │   ├── config/                     # Part 1 AppConfig & SampleDataLoader
│   │   │   ├── ui/console/                 # Part 1 RailwayConsoleApp, ConsolePrinter, InputReader
│   │   │   ├── payment/                    # Part 2: pricing, discount, payment, gateway, retry, circuitbreaker, refund, saga, outbox, PaymentConsoleApp
│   │   │   └── infrastructure/             # Part 3: Spring Boot app, UnifiedRailwayConsoleApp, InfrastructureConsoleApp, persistence, locking, concurrency, transaction, outbox, monitoring, security, reporting, api
│   │   └── resources/
│   │       ├── application.yml             # Base Spring Boot + Flyway + Actuator config
│   │       ├── application-postgres.yml    # PostgreSQL profile (env vars)
│   │       ├── application-h2.yml          # H2 PostgreSQL-mode in-memory profile
│   │       └── logback-spring.xml          # Structured logging with correlation ID
│   └── test/java/com/railway/              # Unit, contract, ArchUnit & embedded/Testcontainers PostgreSQL tests
├── .env.example                            # Environment variable template (no real secrets)
├── .gitignore
├── docker-compose.yml                      # PostgreSQL 16 service definition
├── pom.xml                                 # Unified Maven build with payment, infrastructure & unified profiles
└── README.md                               # This consolidated documentation
```

---

## 7. Core Domain Model & Object Invariants

### Type-Safe Identifiers (`com.railway.domain.identifier`)
Sealed `EntityId` permits `PassengerId`, `TrainId`, `SeatId`, `BookingId`, `TicketId` (and Part 2 defines `PaymentId`, `RefundId`, `IdempotencyKey`, `TransactionReference`). Passing a `TrainId` where a `BookingId` is expected fails at compile time.

### Immutable `Money` Value Object (`com.railway.domain.valueobject.Money`)
Stores amounts strictly as `long amountInPaise` with `java.util.Currency`. Supports `plus`, `minus`, `minusNonNegative`, `times`, and remainder-preserving `allocate(int parts)` using `Math.addExact`/`subtractExact`/`multiplyExact`. `BigDecimal` is used only inside Part 2's `MoneyMath` for percentage/multiplier conversions back to exact `long` paise.

### Enforced Object Invariants

| Class | Enforced Invariants |
|---|---|
| `Passenger` | Non-null `PassengerId`, valid name (2–80 chars), age in `[1, 120]`, non-null `Gender`, normalized 10-digit Indian mobile number (`ContactNumber`) |
| `Train` | Unique 4–6 digit train number, distinct source & destination, valid `Route` matching endpoints, `departureTime < arrivalTime`, unique `SeatId`s, non-negative base fares |
| `Seat` | Non-null `SeatId`, coach, class, type, status; lifecycle `AVAILABLE -> RESERVED -> BOOKED -> AVAILABLE` |
| `Booking` | Non-null passenger/train/PNR/dates/fare; non-negative fare; `CONFIRMED` has `>= 1` seat; `CANCELLED`/`FAILED` retain `0` active seats; unique PNR |
| `Route` | `>= 2` stops, no duplicate station codes, strictly increasing distances, unmodifiable stop list |
| `Payment` | Strictly positive amount, masked instrument only, `0 <= refundedAmount <= amount`, valid `PaymentStatus` transitions |

Design by Contract is enforced at runtime via `com.railway.validation.Contract` (`require`, `requireNonNull`, `requireNonBlank`, `requireState`, `ensure`, `checkInvariant`).

---

## 8. Booking Lifecycle & Seat Allocation

### Booking & Cancellation Lifecycle
1. Select train, inspect availability, choose travel class, seat count (1–6), and optional seat preference.
2. Enter validated passenger details and optional discount coupon / festival flag.
3. Review itemized `FareBreakdown` (base fare, reservation/superfast charges, GST, discounts).
4. Execute two-phase coordinated booking (`TransactionalBookingOrchestrator.bookWithCoordinatedPayment`):
   - **TX1**: Pessimistically lock available seats, reserve via `SeatAllocator`, persist `PENDING` booking and `BOOKING_CREATED` outbox event, then commit.
   - **External I/O**: Invoke `PaymentService.initiatePayment` **outside any open DB transaction**.
   - **TX2**: If `SUCCESS` → confirm booking (`CONFIRMED`), mark seats `BOOKED`, write transaction ledger & `BOOKING_PAYMENT_CONFIRMED` outbox event. If `UNKNOWN` (timeout) → keep `PENDING` for reconciliation. If definitive `FAILED` → mark `FAILED`, release seats, emit `BOOKING_COMPENSATION_TRIGGERED`.
5. **Cancellation**: Lookup by PNR → reject already `CANCELLED`/`FAILED` → `booking.cancel()` clears seats → `seatAllocator.releaseSeats()` restores `AVAILABLE` → emit `BOOKING_CANCELLED` outbox event.

### Seat Allocation Algorithms (`com.railway.allocator`)
- `SequentialSeatAllocator`: Sorts available seats by `(coachNumber, seatNumber)` and reserves the first `N`.
- `PreferenceBasedSeatAllocator`: Scores seats (`+4` matching `SeatType`, `+2` matching `preferredCoach`), falling back gracefully to remaining class seats and returning an `AllocationResult.Success` note.
- Both implementations pass the shared LSP `SeatAllocatorContractTest` suite.

---

## 9. Fare Calculation & Discount Management

```text
Base Fare   = Distance (km) * Class Rate per km (paise) * Train Category Multiplier * Seats
Taxable     = Base Fare + Reservation Charge + Superfast Charge
Tax         = Taxable * Class GST %  (0% GN/SL, 5% CC/3A/2A/1A)
Gross Total = Taxable + Tax
Final Fare  = max(0, Gross Total - Clamped Total Discount)
```

| Class | Code | Rate (paise/km) | Multiplier | Reservation Fee | GST |
|---|---|---:|---:|---:|---:|
| General | `GN` | 45 | 0.60x | ₹0 | 0% |
| Sleeper | `SL` | 75 | 1.00x | ₹20 | 0% |
| AC Chair Car | `CC` | 120 | 1.60x | ₹40 | 5% |
| AC 3-Tier | `3A` | 150 | 2.00x | ₹40 | 5% |
| AC 2-Tier | `2A` | 210 | 2.80x | ₹50 | 5% |
| AC First Class | `1A` | 315 | 4.20x | ₹60 | 5% |

- **Discounts** (`DiscountService`): Chain of Responsibility supporting `STUDENT` (25%) and `SENIOR` (40%) (mutually exclusive), `GROUP4` (15% for 4+ seats), `FESTIVAL` (10%), and coupons (`RAIL10`, `WELCOME100` single-use, `SUPER250` single-use, `DIWALI20`), capped at `60%` of gross fare.

---

## 10. Payment Processing & Refund Management

- **Payment Processors** (`PaymentMethodFactory`): `UPI`, `CREDIT_CARD`, `DEBIT_CARD`, `NET_BANKING`, `WALLET`. Strictly accepts/stores only masked/tokenized descriptors (e.g., `alice@upi`, `VISA-4242`, `HDFC`, `PAYTM-WALLET`).
- **Gateway Simulator & Proxy** (`SimulatedPaymentGateway`, `ResilientPaymentGatewayProxy`): Supports deterministic scripted outcomes, seeded 30% chaos injection, server-side ledger preventing duplicate charges, and `verifyTransaction` reconciliation.
- **Refunds** (`DefaultRefundService`, `CancellationChargePolicy`):
  - `>= 48h` before departure: `10%` (min `₹60`, capped at gross)
  - `12h–47h`: `25%`
  - `4h–11h`: `50%`
  - `< 4h`: `100%` (non-refundable)
  - Failed payment reversal: `₹0`
  - Cumulative refunds are strictly capped at `payment.getRemainingRefundableAmount()`.

---

## 11. Failure Handling, Idempotency, Retry & Circuit Breaker

- **Sealed Failure Taxonomy**: `BusinessFailure` (no retry), `ProgrammerError` (contract/invariant bug, no retry), and `TransientInfrastructureFailure` (`GatewayUnavailable`/`NetworkInterruption`/`ServiceOverloaded` retryable; `GatewayTimeout` has `isOutcomeUnknown=true` and is **never** blindly retried; `CircuitOpen` fails fast). All service methods return `Result<T, E>`.
- **Idempotency** (`IdempotencyStore` / `JpaIdempotencyStore`): SHA-256 request fingerprinting with per-key locking and `UNIQUE` key constraint; identical replays return cached results, while differing payloads for the same key return `BusinessFailure.IdempotencyConflict`.
- **Retry** (`RetryExecutor` + `RetryPolicy`): Bounded `maxAttempts`, exponential backoff with jitter, and strict `totalRetryBudget`.
- **Circuit Breaker** (`CircuitBreaker`): `CLOSED -> OPEN -> HALF_OPEN -> CLOSED` protecting the gateway from cascading retry storms.

---

## 12. Saga & Compensation

`BookingPaymentSaga` and `TransactionalBookingOrchestrator` coordinate distributed booking + payment state:
- **Payment `SUCCESS`**: Confirms booking (`CONFIRMED`), marks seats `BOOKED`, writes ledger & outbox event.
- **Payment `FAILED` (definitive)**: Marks booking `FAILED`, triggers compensation to release reserved seats back to `AVAILABLE`, emits `BOOKING_COMPENSATION_TRIGGERED`.
- **Payment `UNKNOWN` (timeout)**: Retains seats & `PENDING` booking safely until `verifyPayment()` reconciles the actual gateway outcome.

---

## 13. Database Architecture & Migrations

- **Flyway Migrations**: `db/migration/V1__initial_schema.sql` & `V2__seed_sample_data.sql` (packaged into `classpath:db/migration`).
- **15+ Normalized Tables**: `stations`, `passengers`, `trains`, `train_base_fares`, `train_routes`, `coaches`, `seats`, `bookings`, `booking_seats`, `tickets`, `payments`, `refunds`, `transactions`, `outbox_events`, `processed_events`, `idempotency_records`, `audit_logs`.
- **Constraints & Indexes**: Primary/foreign keys, unique `pnr`, unique `train_number`, unique `idempotency_key`, PostgreSQL partial unique index `uq_booking_seats_active_seat_pg` preventing duplicate active seat allocations, `BIGINT` paise columns, and indexes for route/booking/outbox queries.

---

## 14. Transaction Management, Concurrency & Java Memory Model

- **Locking Strategies**:
  - Pessimistic locking: `PessimisticSeatAllocatorService` (`SELECT ... FOR UPDATE`).
  - Optimistic locking: `OptimisticSeatAllocatorService` (`@Version` + bounded retries).
  - Atomic CAS / unique constraint enforcement: `AtomicSeatAllocatorService`.
- **Transaction Isolation** (`DatabaseIsolationDemoService`): Demonstrates PostgreSQL behavior for Dirty Read, Non-Repeatable Read, Phantom Read, Lost Update, and Write Skew.
- **Java Memory Model & Thread Safety** (`JavaMemoryModelShowcase`, `MutableStateClassification`, `BoundedAsyncExecutor`): Safe publication, `ThreadPoolExecutor` with bounded `LinkedBlockingQueue` and `CallerRunsPolicy`, graceful `@PreDestroy` shutdown, and JMM/thread-safety verification via `ThreadSafetyAndJmmTest`.

---

## 15. Aggregate Boundaries & Outbox Pattern

- Aggregate boundaries are documented in [aggregate-boundaries.md](docs/architecture/aggregate-boundaries.md): `Train` owns `Seat` inventory, `Booking` references `TrainId`/`PassengerId` and `Seat` allocations, and `Payment`/`Refund` form separate financial aggregates linked by `BookingId`.
- **Durable Transactional Outbox** (`DurableOutboxService` + `PersistentIdempotentEventConsumer`): Domain mutations and `outbox_events` rows are committed in the same ACID transaction. Background workers poll with `FOR UPDATE SKIP LOCKED` on PostgreSQL, deduplicate via `processed_events(event_id PRIMARY KEY)`, and transition exhausted events to `DEAD_LETTER`.

---

## 16. Design Patterns & SOLID Principles

| Pattern | Implementation | Purpose |
|---|---|---|
| **Strategy** | `SeatAllocator`, `FareStrategy` | Pluggable seat allocation and travel-class pricing |
| **Factory Method** | `PaymentMethodFactory` | Decouples `PaymentService` from payment method processors |
| **Builder** | `PaymentRequest.Builder`, `RefundRequest.Builder`, `FareRequest.Builder`, `RetryPolicy.Builder` | Safe validated construction of immutable objects |
| **Adapter** | `Part1FareCalculatorAdapter`, `Jpa*RepositoryAdapter` | Bridges Part 1/Part 2 contracts and Spring Data JPA entities |
| **Decorator** | `DynamicSurgeFareDecorator`, `IdempotentEventConsumer` | Composes surge pricing and consumer deduplication |
| **Proxy** | `ResilientPaymentGatewayProxy` | Wraps `PaymentGateway` with circuit breaker & failure mapping |
| **Chain of Responsibility** | `DiscountRule` chain in `DiscountService` | Evaluates stacked discount rules with caps |
| **Observer** | `PaymentEventListener`, `CircuitBreakerListener` | Broadcasts lifecycle/state events |
| **Command** | `PaymentCommand`, `PaymentCompensationCommand` | Encapsulates payment and rollback actions |
| **State** | `BookingStatus`, `PaymentStatus`, `RefundStatus`, `CircuitBreakerState`, `SagaState` | Enforces valid lifecycle transitions |

All 5 SOLID principles (SRP, OCP, LSP, ISP, DIP) are applied and verified by `SeatAllocatorContractTest` and `ArchitectureBoundaryTest`.

---

## 17. UML Diagrams & Deployment Architecture

All 10 architecture, ER, class, sequence, and state diagrams live under `docs/uml/`:
- [01-system-component-diagram.md](docs/uml/01-system-component-diagram.md)
- [02-database-er-diagram.md](docs/uml/02-database-er-diagram.md)
- [03-booking-aggregate-class-diagram.md](docs/uml/03-booking-aggregate-class-diagram.md)
- [04-payment-aggregate-class-diagram.md](docs/uml/04-payment-aggregate-class-diagram.md)
- [05-booking-sequence-diagram.md](docs/uml/05-booking-sequence-diagram.md)
- [06-concurrent-seat-booking-sequence-diagram.md](docs/uml/06-concurrent-seat-booking-sequence-diagram.md)
- [07-transaction-boundary-diagram.md](docs/uml/07-transaction-boundary-diagram.md)
- [08-outbox-event-flow-diagram.md](docs/uml/08-outbox-event-flow-diagram.md)
- [09-modular-monolith-architecture-diagram.md](docs/uml/09-modular-monolith-architecture-diagram.md)
- [10-deployment-architecture-diagram.md](docs/uml/10-deployment-architecture-diagram.md)

Additional documentation:
- [aggregate-boundaries.md](docs/architecture/aggregate-boundaries.md) · [modular-monolith-and-security.md](docs/architecture/modular-monolith-and-security.md) · [capacity-estimation.md](docs/capacity-estimation/capacity-estimation.md)
- ADRs: `docs/adr/ADR-001` through `docs/adr/ADR-012`
- Testing Docs: [Part 1 Testing](docs/testing/part-1-testing.md) · [Part 2 Testing](docs/testing/part-2-testing.md) · [Part 3 Testing](docs/testing/part-3-testing.md)
- Deployment Docs: [Local Setup](docs/deployment/local-setup.md) · [Production Deployment](docs/deployment/production-deployment.md) · [Environment Configuration](docs/deployment/environment-configuration.md)

### Integrated Backend Deployment Diagram
```mermaid
flowchart TD
    U[User / Operator] --> B[Spring Boot Backend<br/>RailwayInfrastructureApplication]
    B --> D[(PostgreSQL 16 + Flyway)]
    B --> O[Durable Outbox Worker<br/>FOR UPDATE SKIP LOCKED]
    B --> P[Payment Gateway Simulator<br/>Circuit Breaker + Retry]
    G[GitHub Actions CI<br/>mvn clean verify] --> B
```

> **Standalone Part 1 Mode:** `com.railway.Main` (`RailwayConsoleApp`) runs locally as an interactive Java 21 console with in-memory repositories and no HTTP server.

### Booking State Transition Overview
```mermaid
stateDiagram-v2
    [*] --> PENDING : createPending()
    PENDING --> CONFIRMED : confirm() [seats >= 1]
    PENDING --> FAILED : markFailed(reason)
    PENDING --> CANCELLED : cancel()
    CONFIRMED --> CANCELLED : cancel() [release seats]
    CANCELLED --> [*]
    FAILED --> [*]
```

---

## Part 1 — Testing and Quality Assurance

Detailed test inventory: [docs/testing/part-1-testing.md](docs/testing/part-1-testing.md) (plus [Part 2](docs/testing/part-2-testing.md) and [Part 3](docs/testing/part-3-testing.md)).

### Covered Categories
- **Domain Tests**: `PassengerTest` (16 executions), `TrainTest` (6), `MoneyTest` (5), `TypedIdTest` (3), `BookingInvariantTest` (3) — validates invariants, `Money` immutability & `allocate()`, typed ID cross-type inequality, route monotonicity, and defensive copying.
- **Seat Allocation Tests**: `SequentialSeatAllocatorTest` (5) & `PreferenceBasedSeatAllocatorTest` (6) extending the shared `SeatAllocatorContractTest` (distinct seats, no double allocation, atomic failure, release & re-availability, positive seat count preconditions).
- **Booking Lifecycle Tests**: `BookingServiceTest` (4) & `RepositoryTest` (2) — end-to-end booking, PNR uniqueness, cancellation, seat release & rebooking, repeated cancellation rejection, seat exhaustion, and repository uniqueness.

### Maven Verification Commands
- `mvn clean test` — compiles main & test sources and runs Surefire JUnit 5 + ArchUnit + Embedded PostgreSQL tests (reports in `target/surefire-reports/`).
- `mvn verify` — runs full build, tests, and packages/repackages the Spring Boot JAR.
- `mvn clean package` — cleans `target/`, runs tests, and builds `target/railway-ticket-booking-simulator-1.0.0-SNAPSHOT.jar`.

**Latest Observed Suite Result (`mvn clean verify`):** `Tests run: 104, Failures: 0, Errors: 0, Skipped: 0`.

---

## Deployment Guide

- **Local Deployment** ([docs/deployment/local-setup.md](docs/deployment/local-setup.md)): Run Part 1 standalone (`mvn exec:java`), Unified Console over H2 (`mvn exec:java -Punified -Dspring.profiles.active=h2`), or PostgreSQL via `docker compose up -d postgres`.
- **Production Deployment** ([docs/deployment/production-deployment.md](docs/deployment/production-deployment.md)): Deploy `RailwayInfrastructureApplication` (e.g., on **Render**) backed by managed PostgreSQL 16 (e.g., **Neon PostgreSQL**), with Flyway migrations, `/actuator/health` probes, and environment-based secrets ([docs/deployment/environment-configuration.md](docs/deployment/environment-configuration.md)). Part 1's `Main` console is strictly for local CLI execution and is not deployed as a web service.

---

## 18. Prerequisites, Installation & Database Setup

- **Java 21+**
- **Apache Maven 3.9+**
- **Docker & Docker Compose** (optional — required only for external PostgreSQL; H2 PostgreSQL-mode and Embedded PostgreSQL require no Docker setup)

### Start PostgreSQL via Docker Compose
```bash
cp .env.example .env
# Edit .env and set strong DB_PASSWORD / POSTGRES_PASSWORD values
docker compose up -d postgres
docker compose ps
```

---

## 19. Build, Test & Application Execution

### Build & Run All Tests
```bash
mvn clean test
mvn clean package
```

### Run the Unified 19-Option Console (Recommended)
```bash
# Zero-setup H2 (PostgreSQL compatibility mode + Flyway)
mvn exec:java -Punified -Dspring.profiles.active=h2

# External PostgreSQL (requires docker compose up -d postgres and DB_PASSWORD)
mvn exec:java -Punified -Dspring.profiles.active=postgres
```

### Run Spring Boot Web / Actuator Server or Individual Module Consoles
```bash
mvn spring-boot:run -Dspring-boot.run.profiles=h2                 # REST + Actuator endpoints
mvn exec:java                                                    # Part 1 standalone console
mvn exec:java -Ppayment                                          # Part 2 standalone payment console
mvn exec:java -Pinfrastructure -Dspring.profiles.active=h2       # Part 3 infrastructure test harness
```

---

## 20. Environment Configuration

All secrets are externalized via environment variables (see [.env.example](.env.example)):
- `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD`
- `POSTGRES_PASSWORD`
- `RAILWAY_ADMIN_USER`, `RAILWAY_ADMIN_PASSWORD`
- `RAILWAY_OPERATOR_USER`, `RAILWAY_OPERATOR_PASSWORD`
- `SERVER_PORT` (default `8080`)

If `RAILWAY_ADMIN_PASSWORD` or `RAILWAY_OPERATOR_PASSWORD` is unset, `SecurityConfig` generates an ephemeral startup credential without logging it.

---

## 21. Sample Application Workflow

The unified 19-option console (`UnifiedRailwayConsoleApp`) exposes:
1. View All Trains · 2. Search Trains · 3. View Train Routes and Schedules · 4. Check Seat Availability · 5. View Train Seat Layout · 6. Book Railway Ticket (end-to-end pricing + discount + coordinated payment) · 7. Calculate Ticket Fare · 8. Apply Discount · 9. Make Payment · 10. Verify Payment · 11. View Booking by PNR · 12. Cancel Ticket · 13. Process Refund · 14. View Booking History · 15. View Payment History · 16. View Refund History · 17. View Transaction History · 18. View System Information · 19. Exit.

---

## 22. API & Module Integration Contracts

- **Core Services**: `TrainService`, `PassengerService`, `BookingService`, `FareCalculator`
- **Pricing & Payment Ports**: `PricingService`, `FareCalculationService`, `PaymentService`, `RefundService`, `PaymentGateway`, `IdempotencyStore`, `OutboxPublisher`
- **Persistence Ports**: `TrainRepository`, `BookingRepository`, `PassengerRepository`, `PaymentRepository`, `RefundRepository`, `OutboxRepository`, `TransactionHistoryRepository`
- **HTTP / Actuator**: `InfrastructureController` (`/api/...`), `/actuator/health`, `/actuator/info`, `/actuator/metrics`

---

## 23. Troubleshooting, Future Enhancements & Contributors

### Troubleshooting
- **`POSTGRES_PASSWORD` error on `docker compose up`**: Ensure `.env` exists (copied from `.env.example`) with `POSTGRES_PASSWORD` set.
- **No Docker daemon during `mvn test`**: `AbstractPostgresIntegrationTest` automatically falls back to `zonky` Embedded PostgreSQL when Docker is unavailable.
- **Offline Maven builds**: Run `mvn test -o` after dependencies are cached.

### Future Enhancements
- Real payment service provider (PSP) webhook integration replacing `SimulatedPaymentGateway`.
- Distributed cache (Redis) for train schedule read-heavy queries.
- Dedicated microservice extraction along the existing aggregate and outbox boundaries.

### Contributors
- **Developer 1 (Part 1)**: Core Domain Modelling, Train Management, Seat Allocation & Booking Lifecycle
- **Developer 2 (Part 2)**: Pricing Strategies, Payment Processing, Refunds, Idempotency & Resilience Patterns
- **Developer 3 (Part 3)**: PostgreSQL Persistence, Flyway Migrations, Concurrency, Transactions, Outbox & Observability
