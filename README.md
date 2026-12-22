# Railway Ticket Booking Simulator — Part 1

> **Core Domain Modelling, Train Management, Seat Allocation & Booking Lifecycle**

## 1. Project Introduction

The **Railway Ticket Booking Simulator (Part 1)** is a Java 21, Maven-based, Domain-Driven Design (DDD) console application demonstrating clean object modelling, strict object invariants, immutable value objects, type-safe identifiers, Design by Contract (DbC), Interface Segregation, and the Liskov Substitution Principle (LSP).

It is intentionally built with zero external frameworks and in-memory repositories so that **Part 2** (Pricing, Payments, Refunds, Patterns) and **Part 3** (Database Persistence, Concurrency, Transactions, Monitoring) can integrate directly against stable interfaces without rewriting the core domain model.

---

## 2. Problem Statement

Naive ticket booking systems suffer from common engineering defects:
- Primitive obsession (raw `String` IDs that get accidentally swapped between trains, bookings, and passengers).
- Floating-point rounding errors in fares (`double`/`float` arithmetic drift).
- Double-booking and inconsistent seat state when bookings fail or are cancelled repeatedly.
- Business logic tightly coupled to console I/O and concrete storage classes.

This project solves these problems at the domain boundary using compile-time safety, runtime contract enforcement, and clean layered separation.

---

## 3. Project Objectives

- Model core railway entities (`Passenger`, `Train`, `Seat`, `Booking`, `Ticket`) with documented and enforced invariants.
- Use sealed, strongly typed identifiers (`PassengerId`, `TrainId`, `SeatId`, `BookingId`, `TicketId`).
- Implement an immutable `Money` value object storing exact minor units (`long` paise).
- Provide a pluggable `SeatAllocator` strategy interface with two implementations validated by a shared LSP contract test suite.
- Implement the full booking and cancellation lifecycle with atomic rollback on failure.
- Deliver a robust, crash-proof interactive console interface.

---

## 4. Features

1. View all available trains and inspect full route schedules.
2. Search trains by source/destination route or by keyword (name, number, station).
3. Check seat availability and base fares by travel class.
4. Book tickets with passenger validation, class selection, and optional berth/coach preferences.
5. Generate unique 10-character alphanumeric PNRs and print formatted e-tickets.
6. Look up bookings by PNR.
7. Cancel existing bookings with confirmation, releasing seats back into inventory (repeated cancellations safely rejected).
8. Rebook previously released seats.
9. View complete booking history.
10. View visual coach-by-coach seat layout (`[O]` Available, `[R]` Reserved, `[X]` Booked).

---

## 5. Technology Stack

- **Java 21** (Records, Sealed Interfaces, Pattern Matching, Switch Expressions, Streams, Optional)
- **Apache Maven** (with `-Xlint:all` enabled)
- **JUnit 5** (`junit-jupiter` 5.10.2)
- **In-Memory Repositories** (backed by Java Collections Framework)
- Zero external frameworks or databases in Part 1

---

## 6. Architecture Explanation

The project uses a strict layered architecture:

- **UI Layer (`ui.console`)**: Handles console formatting and safe input parsing. Contains no domain rules.
- **Application Service Layer (`service`)**: Orchestrates workflows (`BookingService`, `TrainService`, `PassengerService`), PNR generation, and fare calculation hooks.
- **Strategy Layer (`allocator`)**: Encapsulates seat allocation algorithms behind the `SeatAllocator` interface.
- **Repository Layer (`repository`, `repository.memory`)**: Abstracts persistence behind generic and domain-specific interfaces.
- **Domain Layer (`domain.*`)**: Pure Java domain entities, immutable value objects, sealed identifiers, and enums — completely independent of UI and database implementations.
- **Cross-Cutting (`validation`, `exception`, `config`)**: DbC contract utilities, custom exceptions, sample data loader, and composition root (`AppConfig`).

---

## 7. Folder Structure

```text
src/
 ├── main/java/com/railway/
 │   ├── Main.java
 │   ├── domain/
 │   │   ├── model/         (Passenger, Seat, Train, Booking, Ticket)
 │   │   ├── valueobject/   (Money, PNR, Station, RouteStop, Route, ContactNumber, SeatPreference)
 │   │   ├── identifier/    (EntityId [sealed], PassengerId, TrainId, SeatId, BookingId, TicketId)
 │   │   └── enums/         (Gender, TravelClass, SeatStatus, SeatType, BookingStatus)
 │   ├── service/           (BookingService, TrainService, PassengerService, PnrGenerator, FareCalculator)
 │   ├── allocator/         (SeatAllocator, AllocationResult [sealed], SequentialSeatAllocator, PreferenceBasedSeatAllocator)
 │   ├── repository/
 │   │   ├── Repository.java, TrainRepository.java, BookingRepository.java, PassengerRepository.java
 │   │   └── memory/        (InMemoryTrainRepository, InMemoryBookingRepository, InMemoryPassengerRepository)
 │   ├── exception/         (RailwayException + 7 domain-specific exceptions)
 │   ├── validation/        (Contract, Validators)
 │   ├── config/            (AppConfig, SampleDataLoader)
 │   └── ui/console/        (RailwayConsoleApp, ConsolePrinter, InputReader)
 └── test/java/com/railway/
     ├── domain/            (PassengerTest, TrainTest, MoneyTest, TypedIdTest, BookingInvariantTest)
     ├── service/           (BookingServiceTest, RepositoryTest)
     ├── allocator/         (SequentialSeatAllocatorTest, PreferenceBasedSeatAllocatorTest)
     └── contract/          (SeatAllocatorContractTest)
```

---

## 8. Domain Model Explanation

- **Entities** (identity equality via typed ID): `Passenger`, `Seat`, `Train`, `Booking`, `Ticket`.
- **Value Objects** (structural equality, deeply immutable): `Money`, `PNR`, `Station`, `RouteStop`, `Route`, `ContactNumber`, `SeatPreference`.
- **Typed Identifiers**: Sealed `EntityId` interface permitted exclusively by `PassengerId`, `TrainId`, `SeatId`, `BookingId`, and `TicketId` records.
- **Why `Money` uses `long` paise**: IEEE-754 floating-point values cannot represent many base-10 fractions accurately (e.g., `0.1 + 0.2 == 0.30000000000000004`). Storing `₹250.50` as `25050L` paise with `Math.addExact` / `subtractExact` / `multiplyExact` ensures exact financial arithmetic and safe overflow detection.

---

## 9. Object Invariants

| Class | Enforced Invariants |
|---|---|
| `Passenger` | Non-null `PassengerId`, valid name (2–80 chars), age in `[1, 120]`, non-null `Gender`, normalized 10-digit Indian mobile number |
| `Train` | Unique 4–6 digit train number (enforced by repository), distinct source & destination, valid route matching endpoints, departure < arrival, unique `SeatId`s, non-negative base fares |
| `Seat` | Non-null `SeatId`, coach, class, type, status; transitions follow `AVAILABLE -> RESERVED -> BOOKED -> AVAILABLE` |
| `Booking` | Non-null passenger/train/PNR/dates/fare; non-negative fare; `CONFIRMED` has ≥ 1 seat; `CANCELLED`/`FAILED` retain 0 active seats; unique PNR |
| `Money` | Non-null currency, currency-compatible operations, immutable integer paise arithmetic |
| `Route` | ≥ 2 stops, no duplicate station codes, strictly increasing distances, unmodifiable stop list |

---

## 10. Booking Lifecycle

1. User selects a train and views seat availability.
2. User chooses travel class, seat count (1–6), and optional berth/coach preference.
3. User enters validated passenger details.
4. `BookingService` validates the request and asks `SeatAllocator` to reserve eligible seats (`AVAILABLE -> RESERVED`).
5. System checks that no candidate seat belongs to an active booking for the same train and journey date.
6. `FareCalculator` computes exact total fare in `Money` (paise).
7. `PnrGenerator` produces a unique 10-character `PNR`.
8. `Booking` is created in `PENDING`, then confirmed (`CONFIRMED`), marking seats `BOOKED`.
9. Booking is persisted in `BookingRepository`, and an immutable `Ticket` is displayed.

**Cancellation Lifecycle:** lookup by PNR → validate existence → reject already `CANCELLED`/`FAILED` → `booking.cancel()` clears seat list → `seatAllocator.releaseSeats()` restores seats to `AVAILABLE` → persist updated booking.

---

## 11. Seat Allocation Algorithm

Both implementations satisfy the `SeatAllocator` contract:
- **`SequentialSeatAllocator`**: Sorts available seats by `(coachNumber, seatNumber)` and reserves the first `N` seats.
- **`PreferenceBasedSeatAllocator`**: Scores available seats (`+4` matching `SeatType`, `+2` matching `preferredCoach`), sorts by descending score then `(coachNumber, seatNumber)`, and reserves the top `N` seats. Falls back gracefully if fewer preferred seats remain and returns a descriptive note inside `AllocationResult.Success`.

---

## 12. Design by Contract

Enforced at runtime via `com.railway.validation.Contract`:
- `require(...)` / `requireNonNull(...)` / `requireNonBlank(...)` — method preconditions
- `requireState(...)` — lifecycle state guards
- `ensure(...)` — method postconditions
- `checkInvariant(...)` — aggregate/entity invariants

---

## 13. How to Install and Run

**Prerequisites:** Java 21+ and Apache Maven 3.8+

```bash
# Build and package the project
mvn clean package

# Run via Maven exec plugin
mvn exec:java

# Or run the packaged JAR directly
java -jar target/railway-ticket-booking-simulator-1.0.0-SNAPSHOT.jar
```

---

## 14. How to Execute Tests

```bash
mvn test
```

Runs 50 JUnit 5 tests covering:
- Passenger, Train, Route, and Booking invariants (positive & negative tests)
- `Money` exact arithmetic, immutability, allocation without lost paise, currency mismatch
- Typed ID equality and cross-type separation
- Shared `SeatAllocatorContractTest` executed against both `SequentialSeatAllocator` and `PreferenceBasedSeatAllocator`
- Full booking, cancellation, rebooking, repeated cancellation rejection, seat exhaustion, and PNR uniqueness
- Repository search and uniqueness enforcement

---

## 15. Sample Console Output

```text
+--------------------------------------------------------------+
|                 RAILWAY E-TICKET CONFIRMATION                |
+--------------------------------------------------------------+
| Ticket ID   : TKT-733B9A94                                   |
| PNR         : BUZ48CBTH3                                     |
| Passenger   : Satyam Kumar                                   |
| Train       : 12952 - Mumbai Rajdhani Express                |
| Route       : NDLS -> CSMT                                   |
| Departure   : 21-Dec-2026 16:55                              |
| Arrival     : 22-Dec-2026 08:35                              |
| Class       : Second AC (2A)                                 |
| Seat(s)     : B1-1, B1-6                                     |
| Total Fare  : ₹5900.00                                       |
| Issued At   : 21-Dec-2026 11:43                              |
+--------------------------------------------------------------+
  Note: All 2 seat(s) matched requested preference
```

---

## 16. Integration Instructions for Parts 2 and 3

### For Part 2 (Fare Pricing, Payments, Refunds, Design Patterns)
- **Pricing**: Implement `com.railway.service.FareCalculator` (e.g., Strategy/Decorator for dynamic pricing, senior discounts, GST) and inject it into `BookingService` inside `AppConfig`.
- **Fare Updates**: While a `Booking` is in `PENDING` state, `booking.updateFare(Money)` accepts the recalculated non-negative fare.
- **Payment Failures**: Call `booking.markFailed(reason)` and release seats via `seatAllocator.releaseSeats(train, released)` to keep inventory consistent.
- **Do not** add payment or pricing fields directly inside `Booking`.

### For Part 3 (Database Persistence, Concurrency, Transactions, Monitoring)
- Implement `TrainRepository`, `BookingRepository`, and `PassengerRepository` backed by JDBC/JPA/SQL.
- Swap `InMemory*Repository` instantiations in `AppConfig` without changing domain entities or services.
- Wrap `BookingService.bookTicket(...)` and `cancelBooking(...)` in database transactions and row/optimistic locking when adding concurrency.

---

## UML Diagrams

### Class Diagram

```mermaid
classDiagram
    class EntityId {
        <<sealed interface>>
        +value() String
    }
    class PassengerId
    class TrainId
    class SeatId
    class BookingId
    class TicketId
    EntityId <|.. PassengerId
    EntityId <|.. TrainId
    EntityId <|.. SeatId
    EntityId <|.. BookingId
    EntityId <|.. TicketId

    class Money {
        -long amountInPaise
        -Currency currency
        +plus(Money) Money
        +minus(Money) Money
        +times(long) Money
        +allocate(int) List~Money~
    }

    class Train {
        -TrainId trainId
        -String trainNumber
        -Route route
        -Map~SeatId, Seat~ seatInventory
        +getAvailableSeatsByClass(TravelClass) List~Seat~
    }

    class Seat {
        -SeatId seatId
        -SeatStatus status
        +reserve()
        +markBooked()
        +release()
    }

    class Passenger {
        -PassengerId passengerId
        -String fullName
        -int age
        -ContactNumber contactNumber
    }

    class Booking {
        -BookingId bookingId
        -PNR pnr
        -Money totalFare
        -BookingStatus status
        +confirm()
        +cancel() List~Seat~
        +markFailed(String) List~Seat~
    }

    class SeatAllocator {
        <<interface>>
        +allocateSeats(Train, TravelClass, int, SeatPreference) AllocationResult
        +releaseSeats(Train, Collection)
        +findAvailableSeats(Train, TravelClass) List~Seat~
        +isSeatAvailable(Train, SeatId) boolean
    }

    Train "1" *-- "1..*" Seat
    Booking "*" --> "1" Passenger
    Booking "*" --> "1" Train
    Booking "1" o-- "*" Seat
    Booking --> Money
    SeatAllocator <|.. SequentialSeatAllocator
    SeatAllocator <|.. PreferenceBasedSeatAllocator
```

### Booking Sequence Diagram

```mermaid
sequenceDiagram
    actor User
    participant Console as RailwayConsoleApp
    participant Service as BookingService
    participant TrainRepo as TrainRepository
    participant Allocator as SeatAllocator
    participant Fare as FareCalculator
    participant PNRGen as PnrGenerator
    participant BookRepo as BookingRepository

    User->>Console: Select train, class, seats, preferences, passenger
    Console->>Service: bookTicket(BookingRequest)
    Service->>TrainRepo: findByTrainNumber(trainNumber)
    TrainRepo-->>Service: Train
    Service->>Allocator: allocateSeats(train, class, count, preference)
    Allocator-->>Service: AllocationResult.Success(reservedSeats)
    Service->>Fare: calculateFare(train, class, count)
    Fare-->>Service: Money (exact paise)
    Service->>PNRGen: generateUniquePnr()
    PNRGen-->>Service: PNR
    Service->>Service: Booking.createPending() -> booking.confirm()
    Service->>BookRepo: save(booking)
    Service-->>Console: BookingConfirmation(booking, ticket, note)
    Console-->>User: Display formatted e-ticket
```

### Booking State Transition Diagram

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

## Class Responsibility Table

| Package / Class | Responsibility |
|---|---|
| `domain.identifier.*` | Compile-time type-safe entity identifiers (`EntityId` sealed hierarchy) |
| `domain.valueobject.Money` | Exact, immutable integer-paise monetary arithmetic |
| `domain.valueobject.Route` / `RouteStop` / `Station` | Immutable validated train routes and stations |
| `domain.valueobject.PNR` / `ContactNumber` / `SeatPreference` | Validated domain value objects |
| `domain.model.Passenger` | Passenger entity with age, name, and phone invariants |
| `domain.model.Train` | Aggregate root owning route, schedule, fares, and seat inventory |
| `domain.model.Seat` | Physical seat entity managing `AVAILABLE`/`RESERVED`/`BOOKED` transitions |
| `domain.model.Booking` | Aggregate root governing booking lifecycle and seat-retention invariants |
| `domain.model.Ticket` | Immutable ticket snapshot issued upon booking confirmation |
| `allocator.SeatAllocator` | Strategy contract + `SequentialSeatAllocator` & `PreferenceBasedSeatAllocator` |
| `repository.*` | Persistence interfaces (`Repository<T, ID>`) and Part 1 in-memory stores |
| `service.BookingService` | End-to-end booking and cancellation orchestration |
| `service.TrainService` / `PassengerService` | Train discovery, availability queries, and passenger registration |
| `service.FareCalculator` | Extension hook for Part 2 pricing rules |
| `validation.Contract` / `Validators` | Runtime Design-by-Contract guards and format validators |
| `config.AppConfig` / `SampleDataLoader` | Dependency wiring and realistic sample dataset loader |
| `ui.console.*` | Interactive menu, safe input reader, and formatted console printer |

---

## Part 2 — Pricing, Payment Processing, Refunds & Failure Management

Part 2 has been implemented under `src/main/java/com/railway/payment/` (with tests under `src/test/java/com/railway/payment/`) without duplicating or modifying any Part 1 domain model.

- See [PAYMENT_README.md](PAYMENT_README.md) for full architecture, failure taxonomy, idempotency, retry, circuit breaker, saga/compensation, transactional outbox contract, SOLID & design patterns, all 6 Mermaid UML diagrams, and Part 1/Part 3 integration contracts.
- Run Part 2 Console: `mvn exec:java -Ppayment`
- Run all Part 1 + Part 2 tests: `mvn test`

---

## Part 3 — Database Persistence, Concurrency, Transactions & System Architecture

Part 3 has been implemented under `src/main/java/com/railway/infrastructure/` (with Flyway migrations under `db/migration/`, reference PostgreSQL DDL in `db/schema.sql`, UML diagrams in `docs/uml/`, 12 ADRs in `docs/adr/`, capacity estimation in `docs/capacity-estimation/`, and PostgreSQL/ArchUnit tests under `src/test/java/com/railway/infrastructure/`).

- See [INFRASTRUCTURE_README.md](INFRASTRUCTURE_README.md) for full architecture, database design, concurrency & JMM controls, transaction isolation demos, outbox recovery, observability, security, and exact commands.
- Start PostgreSQL: `docker compose up -d postgres`
- Run Infrastructure Test Console: `mvn exec:java -Pinfrastructure -Dspring.profiles.active=h2` (or `postgres`)
- Run all Part 1 + Part 2 + Part 3 tests: `mvn test`
