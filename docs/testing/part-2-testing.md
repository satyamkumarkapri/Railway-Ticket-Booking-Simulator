# Part 2 — Testing and Quality Assurance

Part 2 is verified under `src/test/java/com/railway/payment/` using JUnit 5 and Mockito:

- `FareAndDiscountTest`: Class strategies, GST, surge decorator, student/senior mutual exclusion, coupon caps, non-negative floor.
- `PaymentProcessingTest`: Payment lifecycle, masked descriptors, status transitions.
- `PaymentGatewayMockTest`: Deterministic & mocked gateway outcomes.
- `IdempotencyTest`: SHA-256 fingerprint replay and conflict detection.
- `RetryExecutorTest`: Bounded retries, exponential backoff, retry budget, refusal to retry business errors or `UNKNOWN` timeouts.
- `CircuitBreakerTest`: `CLOSED -> OPEN -> HALF_OPEN -> CLOSED` transitions.
- `RefundServiceTest`: Cancellation slabs, partial/full refunds, cumulative cap, timeout reconciliation.
- `FailureTaxonomyTest`: Sealed `BusinessFailure`, `TransientInfrastructureFailure`, `ProgrammerError`, and `Result<T, E>`.
- `SagaOutboxChaosTest`: Seeded 30% chaos injection, zero duplicate charges, compensation, and outbox delivery.

```bash
mvn test -Dtest="com.railway.payment.**"
```
