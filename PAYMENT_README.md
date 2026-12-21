# Railway Ticket Booking Simulator — Part 2
## Pricing, Payment Processing, Refunds & Failure Management

> Complete Java 21 / Maven implementation integrating directly with **Part 1**'s shared domain models (`Money`, `BookingId`, `Booking`, `Train`, `Passenger`, `TravelClass`, `FareCalculator`, `SeatAllocator`, `BookingRepository`) without duplicating or overwriting any Part 1 class.

---

## 1. Project Overview

Part 2 adds production-grade financial and resilience subsystems under `com.railway.payment`:

- **Fare Calculation & Strategy Pattern** (`pricing.strategy`, `pricing.service`): exact distance/class/category pricing, GST, reservation & superfast charges, and dynamic surge decorator.
- **Discount Engine** (`DiscountService`, `DiscountRules`): Chain of Responsibility supporting Student, Senior Citizen, Group (4+ seats), Festival, and single-use/percentage/fixed Coupons with mutual-exclusion stacking rules and non-negative floor.
- **Payment Processing & Factory Method** (`payment.processor`, `payment.service`): UPI, Credit Card, Debit Card, Net Banking, and Wallet processors validating only masked/tokenized descriptors (never raw card numbers, CVVs, banking passwords, or UPI PINs).
- **Simulated Gateway & Circuit Breaker Proxy** (`payment.gateway`, `circuitbreaker`): deterministic scripted outcomes, seeded 30% chaos injection, server-side ledger proving zero duplicate charges, and `CLOSED / OPEN / HALF_OPEN` circuit breaker protection.
- **Idempotency** (`idempotency`): SHA-256 request fingerprinting, atomic reservation, collision rejection, per-key concurrency locking, and safe `UNKNOWN` handling.
- **Sealed Failure Taxonomy** (`failure`): distinct `BusinessFailure`, `TransientInfrastructureFailure`, and `ProgrammerError` hierarchies with `Result<T, E>` plus checked/unchecked exception types.
- **Retry Management** (`retry`): exponential backoff, jitter, retry budget, and strict refusal to blindly retry `UNKNOWN` timeout outcomes.
- **Refund Management** (`refund`): full/partial refunds, failed-payment reversals, Indian-Railways-style cancellation charge slabs, idempotency, cumulative cap, and timeout reconciliation.
- **Saga & Compensation** (`saga`): booking confirmation on success, seat release compensation on definitive failure, and safe seat retention pending reconciliation on timeout.
- **Transactional Outbox** (`outbox`): persistent-contract event recording, retry delivery, dead-lettering, and `IdempotentEventConsumer`.
- **Interactive Console App** (`PaymentConsoleApp`): 13-option CLI simulator with formatted receipts and chaos/idempotency/circuit-breaker demos.

---

## 2. Pricing Architecture

Formula:
```text
Base Fare   = Distance (km) × Class Rate per km (paise) × Train Category Multiplier × Seats
Taxable     = Base Fare + Reservation Charge + Superfast Charge
Tax         = Taxable × Class GST %  (0% GN/SL, 5% CC/3A/2A/1A)
Gross Total = Taxable + Tax
Final Fare  = max(0, Gross Total − Clamped Total Discount)
```

- All monetary values use Part 1's immutable `com.railway.domain.valueobject.Money` (`long` paise).
- `BigDecimal` is used solely inside `MoneyMath` for decimal multipliers/percentages with `RoundingMode.HALF_UP` conversion back to exact `long` paise. Zero `double` or `float` arithmetic is used for money.
- Travel classes are keyed by extensible `FareClassCode` (bridging Part 1's `TravelClass` enum plus `GENERAL("GN")`). Adding a new travel class (e.g., Vistadome `"VD"`) only requires implementing `FareStrategy` and calling `FareStrategyRegistry.register(...)`.

### Strategy Matrix

| Class | Code | Rate (paise/km) | Multiplier | Reservation Fee | GST |
|---|---|---:|---:|---:|---:|
| General | `GN` | 45 | 0.60x | ₹0 | 0% |
| Sleeper | `SL` | 75 | 1.00x | ₹20 | 0% |
| AC Chair Car | `CC` | 120 | 1.60x | ₹40 | 5% |
| AC 3-Tier | `3A` | 150 | 2.00x | ₹40 | 5% |
| AC 2-Tier | `2A` | 210 | 2.80x | ₹50 | 5% |
| AC First Class | `1A` | 315 | 4.20x | ₹60 | 5% |

### Discount Combination Rules
- `STUDENT` (25%) and `SENIOR` (40%) passenger concessions are **mutually exclusive**.
- `GROUP4` (15% for 4+ seats), `FESTIVAL` (10%), and promotional coupons stack up to the configured cap (`60%` of gross fare by default) and can never make the final fare negative.
- Single-use coupons (`WELCOME100`, `SUPER250`) are tracked and rejected on reuse.

---

## 3. Payment & Refund Lifecycles

### Payment Lifecycle
1. Caller submits `PaymentRequest` (reusing Part 1 `BookingId` & `Money`) with an `IdempotencyKey`.
2. Per-key lock + atomic `IdempotencyStore.reserve(key, sha256Fingerprint)` executes:
   - Identical key + identical payload → returns cached result (`idempotentReplay = true`).
   - Identical key + different payload → returns `BusinessFailure.IdempotencyConflict`.
3. `PaymentMethodFactory` selects the matching processor to validate & mask the instrument descriptor.
4. `Payment` is persisted as `INITIATED`, emits `PAYMENT_INITIATED` outbox event, transitions to `PROCESSING`.
5. `RetryExecutor` invokes `ResilientPaymentGatewayProxy` (which wraps `CircuitBreaker`).
6. Outcome:
   - `SUCCESS` / `DUPLICATE_REQUEST` → `SUCCESS`, emits `PAYMENT_SUCCEEDED`.
   - `TIMEOUT` → `UNKNOWN`, emits `PAYMENT_UNKNOWN` (**never blindly retried!**).
   - `UNAVAILABLE` → retried only within `RetryPolicy` budget; if exhausted → `FAILED`.
   - Business decline → `FAILED` immediately without retry and without tripping the circuit breaker.
7. `verifyPayment(paymentId)` reconciles `UNKNOWN` payments via `gateway.verifyTransaction(...)`.

### Refund Lifecycle
- Cancellation charge slabs (`CancellationChargePolicy.standardRailwayPolicy()`):
  - `≥ 48h` before departure: `10%` (min `₹60`, capped at gross amount)
  - `12h–47h`: `25%`
  - `4h–11h`: `50%`
  - `< 4h`: `100%` (non-refundable)
  - Failed payment reversal: `₹0`
- Cumulative refunds are strictly capped at `payment.getAmount()` via `payment.getRemainingRefundableAmount()`.
- Refund operations are idempotent using `IdempotencyStore` and SHA-256 request fingerprints.
- Timed-out refunds enter `UNKNOWN` and are resolved via `reconcileRefund(refundId)`.

---

## 4. Failure Taxonomy

| Category | Type | Examples | Retry? |
|---|---|---|---|
| A. Expected Business | `BusinessFailure` (sealed) / `PaymentBusinessException` (checked) | `InsufficientBalance`, `InvalidPaymentDetails`, `PaymentRejected`, `InvalidCoupon`, `BookingNotEligibleForRefund`, `IdempotencyConflict`, `RefundLimitExceeded`, `DuplicateOperation`, `PaymentNotFound` | **No** |
| B. Programmer Errors | `ProgrammerError` (sealed) / `PaymentContractException` (unchecked) | `ContractViolation`, `InvalidStateTransition`, `InvariantViolation` | **No** |
| C. Transient Infra | `TransientInfrastructureFailure` (sealed) / `TransientPaymentException` (checked) | `GatewayUnavailable`, `NetworkInterruption`, `ServiceOverloaded` (`isRetryable=true`); `GatewayTimeout` (`isOutcomeUnknown=true`, `isRetryable=false`); `CircuitOpen` (`isRetryable=false`) | **Only when `isRetryable && !isOutcomeUnknown`** |

All core service methods return `Result<T, E>` (a sealed `Success`/`Failure` type) so callers handle expected failures explicitly with exhaustive Java 21 pattern matching.

---

## 5. Why Uncontrolled Retries Cause Cascading Failures

When a payment gateway slows down or drops requests, immediate unbounded retries multiply traffic (`N` callers × `R` retries = storm). Caller threads remain blocked waiting for timeouts, connection pools saturate, and the recovering gateway is crushed before it can drain its backlog.

`RetryPolicy` + `RetryExecutor` + `CircuitBreaker` prevent this by:
1. Bounding attempts (`maxAttempts`).
2. Spreading retry traffic via exponential backoff + randomized jitter.
3. Capping total wait time with a strict `totalRetryBudget`.
4. Refusing to retry business errors or ambiguous `TIMEOUT` outcomes.
5. Failing fast via `CircuitBreaker` once consecutive infrastructure failures hit `failureThreshold`.

---

## 6. Outbox Pattern & Production Persistence Contract (Part 3)

Every payment, refund, and saga milestone records an `OutboxEvent` (`eventId`, `eventType`, `aggregateId`, `payload`, `createdAt`, `processingStatus`, `retryCount`, `lastError`).

**Required Part 3 Production Contract:**
1. Persist domain mutations (`payments`, `refunds`, `bookings`) **and** `outbox_events` rows inside the **same ACID database transaction**.
2. Back `IdempotencyStore` with a `UNIQUE` index on `idempotency_key` (storing SHA-256 `request_fingerprint` and `resource_id`).
3. Relay workers must poll using `SELECT ... FROM outbox_events WHERE processing_status IN ('PENDING','FAILED') ORDER BY created_at LIMIT N FOR UPDATE SKIP LOCKED`.
4. Consumers must wrap handlers with `IdempotentEventConsumer` backed by a persisted `processed_events(event_id PRIMARY KEY)` table to guarantee at-least-once delivery has exactly-once business effect.
5. Events exceeding `maxRetries` transition to `DEAD_LETTER` for operator inspection/replay.

---

## 7. Design Patterns & SOLID Principles

| Pattern | Implementation | Problem Solved | Trade-off | Unnecessary When |
|---|---|---|---|---|
| **Strategy** | `FareStrategy` + concrete class strategies | Separates travel-class pricing algorithms; eliminates scattered `if-else`/`switch` | More small classes | Only 1–2 static fare formulas exist |
| **Factory Method** | `PaymentMethodFactory` | Decouples `PaymentService` from concrete payment processors | Extra indirection layer | Only one payment method is supported |
| **Builder** | `PaymentRequest.Builder`, `RefundRequest.Builder`, `FareRequest.Builder`, `RetryPolicy.Builder` | Safe readable construction of multi-field immutable objects | Boilerplate builder code | Records with ≤ 3 required fields |
| **Adapter** | `Part1FareCalculatorAdapter` | Adapts Part 2 `FareCalculationService` to Part 1's `FareCalculator` | Thin mapping layer | Single unified service interface |
| **Decorator** | `DynamicSurgeFareDecorator`, `IdempotentEventConsumer` | Composes surge pricing and consumer deduplication dynamically | Layered debugging stack | Cross-cutting behavior is fixed forever |
| **Proxy** | `ResilientPaymentGatewayProxy` | Transparently adds circuit breaking & failure classification around `PaymentGateway` | Extra hop per call | Local in-process dependency |
| **Chain of Responsibility** | `DiscountRule` chain in `DiscountService` | Evaluates independent discount rules with explicit stacking & caps | Must manage rule ordering | Single flat discount rule |
| **Observer** | `PaymentEventListener`, `CircuitBreakerListener` | Broadcasts lifecycle/state transitions for metrics & auditing | Callback ordering/error isolation | No external listeners exist |
| **Command** | `PaymentCommand`, `PaymentCompensationCommand` | Encapsulates payment & rollback actions cleanly | Slight abstraction overhead | Direct single synchronous call |
| **State** | `PaymentStatus`, `RefundStatus`, `CircuitBreakerState`, `SagaState` | Enforces valid transitions and rejects illegal jumps | Explicit transition tables | Simple boolean flags |

**SOLID:**
- **SRP**: Pricing, discounts, idempotency, retries, circuit breaking, refunds, outbox, and sagas live in separate cohesive classes.
- **OCP**: Register new `FareStrategy` classes, `DiscountRule`s, or `PaymentProcessor`s without editing core services.
- **LSP**: All `FareStrategy`, `PaymentProcessor`, `PaymentGateway`, and repository implementations honor identical interface contracts.
- **ISP**: Narrow focused interfaces (`PaymentGateway`, `IdempotencyStore`, `OutboxPublisher`, `PaymentRepository`, `RefundRepository`).
- **DIP**: Application services depend exclusively on interfaces wired in `PaymentModuleConfig`.

---

## 8. UML Diagrams

### 8.1 Fare Calculation Class Diagram
```mermaid
classDiagram
    class FareCalculator {
        <<interface - Part 1>>
        +calculateFare(Train, TravelClass, int) Money
    }
    class Part1FareCalculatorAdapter
    class FareCalculationService {
        <<interface>>
        +calculateFare(FareRequest) Result
    }
    class DefaultFareCalculationService
    class DynamicSurgeFareDecorator
    class FareStrategyRegistry
    class FareStrategy {
        <<interface>>
        +classCode() FareClassCode
        +ratePerKmPaise() long
        +classMultiplier() BigDecimal
        +reservationCharge() Money
        +taxPercentage() BigDecimal
    }
    class GeneralFareStrategy
    class SleeperFareStrategy
    class ChairCarFareStrategy
    class AC3TierFareStrategy
    class AC2TierFareStrategy
    class FirstClassFareStrategy
    class DiscountService
    class DiscountRule {
        <<interface>>
        +apply(DiscountContext) Result
    }

    FareCalculator <|.. Part1FareCalculatorAdapter
    Part1FareCalculatorAdapter --> FareCalculationService
    FareCalculationService <|.. DefaultFareCalculationService
    FareCalculationService <|.. DynamicSurgeFareDecorator
    DynamicSurgeFareDecorator --> FareCalculationService
    DefaultFareCalculationService --> FareStrategyRegistry
    DefaultFareCalculationService --> DiscountService
    FareStrategyRegistry o-- FareStrategy
    FareStrategy <|.. GeneralFareStrategy
    FareStrategy <|.. SleeperFareStrategy
    FareStrategy <|.. ChairCarFareStrategy
    FareStrategy <|.. AC3TierFareStrategy
    FareStrategy <|.. AC2TierFareStrategy
    FareStrategy <|.. FirstClassFareStrategy
    DiscountService o-- DiscountRule
```

### 8.2 Payment Processing Sequence Diagram
```mermaid
sequenceDiagram
    actor Client
    participant PS as DefaultPaymentService
    participant Idemp as IdempotencyStore
    participant Factory as PaymentMethodFactory
    participant Retry as RetryExecutor
    participant Proxy as ResilientPaymentGatewayProxy
    participant CB as CircuitBreaker
    participant GW as PaymentGateway
    participant Outbox as OutboxPublisher

    Client->>PS: initiatePayment(PaymentRequest)
    PS->>Idemp: reserve(key, sha256Fingerprint)
    alt Existing matching request
        Idemp-->>PS: ExistingMatch
        PS-->>Client: Cached PaymentResult (replay=true)
    else Conflicting payload for same key
        Idemp-->>PS: Conflict
        PS-->>Client: Failure(IdempotencyConflict)
    else Acquired
        PS->>Factory: createProcessor(method)
        Factory-->>PS: PaymentProcessor (validate & mask)
        PS->>Outbox: record(PAYMENT_INITIATED)
        PS->>Retry: execute(charge)
        Retry->>Proxy: charge(request)
        Proxy->>CB: allowRequest()
        alt Circuit OPEN
            CB-->>Proxy: false
            Proxy-->>Retry: UNAVAILABLE (CIRCUIT_OPEN)
        else Allowed
            Proxy->>GW: charge(request)
            GW-->>Proxy: GatewayChargeResponse
            Proxy->>CB: recordSuccess() / recordFailure()
            Proxy-->>Retry: response
        end
        alt SUCCESS
            PS->>Outbox: record(PAYMENT_SUCCEEDED)
            PS-->>Client: Success(PaymentResult)
        else TIMEOUT
            PS->>Outbox: record(PAYMENT_UNKNOWN)
            PS-->>Client: Failure(GatewayTimeout - reconcile!)
        else FAILED
            PS->>Outbox: record(PAYMENT_FAILED)
            PS-->>Client: Failure(Business/Infra failure)
        end
    end
```

### 8.3 Payment State Transition Diagram
```mermaid
stateDiagram-v2
    [*] --> INITIATED : initiate()
    INITIATED --> PROCESSING : markProcessing()
    INITIATED --> FAILED : validation/cancel
    PROCESSING --> SUCCESS : gateway captured
    PROCESSING --> FAILED : gateway declined / exhausted retries
    PROCESSING --> UNKNOWN : network timeout
    UNKNOWN --> SUCCESS : verifyPayment() confirmed captured
    UNKNOWN --> FAILED : verifyPayment() confirmed not captured
    SUCCESS --> REFUND_PENDING : initiate refund
    REFUND_PENDING --> REFUNDED : full cumulative refund complete
    REFUND_PENDING --> SUCCESS : partial refund complete / refund failed
    FAILED --> [*]
    REFUNDED --> [*]
```

### 8.4 Refund Sequence Diagram
```mermaid
sequenceDiagram
    actor Caller
    participant RS as DefaultRefundService
    participant Idemp as IdempotencyStore
    participant PayRepo as PaymentRepository
    participant Policy as CancellationChargePolicy
    participant GW as PaymentGateway
    participant Outbox as OutboxPublisher

    Caller->>RS: processRefund(RefundRequest)
    RS->>Idemp: reserve(key, fingerprint)
    RS->>PayRepo: findById(paymentId)
    RS->>RS: Verify captured & amount <= remainingRefundable
    RS->>Policy: calculateCharge(gross, hoursBefore, reversal)
    Policy-->>RS: cancellationCharge
    RS->>Outbox: record(REFUND_REQUESTED)
    RS->>GW: refund(netRefundAmount)
    alt SUCCESS
        GW-->>RS: SUCCESS(ref)
        RS->>PayRepo: applyRefund(gross) & save
        RS->>Outbox: record(REFUND_COMPLETED)
        RS-->>Caller: Success(Refund)
    else TIMEOUT
        GW-->>RS: TIMEOUT
        RS->>RS: markUnknown()
        RS-->>Caller: Failure(GatewayTimeout)
    end
```

### 8.5 Saga Workflow Diagram
```mermaid
stateDiagram-v2
    [*] --> BOOKING_CREATED
    BOOKING_CREATED --> SEATS_RESERVED : SeatAllocator reserves seats
    SEATS_RESERVED --> PAYMENT_INITIATED : PaymentService.initiatePayment()
    PAYMENT_INITIATED --> PAYMENT_VERIFIED : payment SUCCESS
    PAYMENT_VERIFIED --> BOOKING_CONFIRMED : booking.confirm() + Outbox
    PAYMENT_INITIATED --> PAYMENT_UNKNOWN_PENDING_RECONCILIATION : TIMEOUT (keep seats!)
    PAYMENT_UNKNOWN_PENDING_RECONCILIATION --> PAYMENT_VERIFIED : verify = SUCCESS
    PAYMENT_UNKNOWN_PENDING_RECONCILIATION --> COMPENSATING : verify = FAILED
    PAYMENT_INITIATED --> COMPENSATING : definitive FAILED
    COMPENSATING --> COMPENSATED_FAILED : markFailed() + releaseSeats() + Outbox
    BOOKING_CONFIRMED --> [*]
    COMPENSATED_FAILED --> [*]
```

### 8.6 Circuit Breaker State Diagram
```mermaid
stateDiagram-v2
    [*] --> CLOSED
    CLOSED --> OPEN : consecutiveFailures >= failureThreshold
    OPEN --> OPEN : reject fast (no gateway call)
    OPEN --> HALF_OPEN : recoveryTimeout elapsed
    HALF_OPEN --> OPEN : probe failure
    HALF_OPEN --> CLOSED : halfOpenMaxCalls probes succeed
```

---

## 9. Integration Contracts for Parts 1 and 3

| Interface | Key Methods | Types Reused / Returned | Notes for Part 1 & Part 3 |
|---|---|---|---|
| `FareCalculationService` | `calculateFare(FareRequest)`, `calculateFare(Train, TravelClass, Passenger, int, String, boolean)` | `Result<FareBreakdown, BusinessFailure>` | Reuses Part 1 `Train`, `TravelClass`, `Passenger`, `Money` |
| `PricingService` | `quoteFare(...)`, `quoteForBooking(...)`, `registerCoupon(...)`, `confirmCouponUsed(...)` | `Result<FareBreakdown, BusinessFailure>` | High-level facade for checkout flows |
| `FareCalculator` (Part 1) | `calculateFare(Train, TravelClass, int)` | `Money` | Implemented by `Part1FareCalculatorAdapter` |
| `PaymentService` | `initiatePayment`, `verifyPayment`, `getPaymentStatus`, `cancelPayment`, `processRefund` | `Result<PaymentResult, RailwayPaymentFailure>` | Thread-safe idempotent service |
| `RefundService` | `processRefund`, `reverseFailedPayment`, `reconcileRefund`, `getRefundHistoryFor*` | `Result<Refund, RailwayPaymentFailure>` | Enforces cumulative refund limits |
| `PaymentRepository` | `save`, `findById`, `findByBookingId`, `findByIdempotencyKey`, `findByTransactionReference`, `findAll` | `Payment`, `BookingId` | Part 3 swaps in JDBC/JPA implementation |
| `RefundRepository` | `save`, `findById`, `findByPaymentId`, `findByBookingId`, `findByIdempotencyKey`, `findAll` | `Refund`, `BookingId` | Part 3 swaps in JDBC/JPA implementation |
| `PaymentGateway` | `charge`, `verifyTransaction`, `refund` | Gateway DTO records | Swap `SimulatedPaymentGateway` with real PSP adapter |
| `OutboxPublisher` | `record`, `publishPending`, `subscribe` | `OutboxEvent`, `OutboxEventType` | Part 3 wraps `record` inside ACID DB transaction |

---

## 10. Build, Test, and Run Commands

```bash
# Compile and run all Part 1 + Part 2 JUnit 5 & Mockito tests
mvn test

# Package JAR
mvn clean package

# Run Part 2 Interactive Payment Management Console
mvn exec:java -Ppayment
# (or)
mvn exec:java -Dexec.mainClass=com.railway.payment.PaymentConsoleApp

# Run Part 1 Interactive Booking Console (unchanged)
mvn exec:java
```
