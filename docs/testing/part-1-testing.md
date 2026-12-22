# Part 1 — Testing and Quality Assurance

Part 1 is verified by **33 JUnit 5 tests** across 9 test classes under `src/test/java/com/railway/`, covering domain invariants, exact integer-paise `Money` arithmetic, typed identifiers, shared `SeatAllocator` LSP contracts, booking/cancellation lifecycles, and repository uniqueness.

## Test Inventory & Observed Counts

| Test Class | Scope | Executed | Passed | Failed | Skipped |
|---|---|---:|---:|---:|---:|
| `com.railway.domain.PassengerTest` | Passenger creation, name/age/phone validation, ID equality | 16 | 16 | 0 | 0 |
| `com.railway.domain.TrainTest` | Train creation, identical endpoints, time order, duplicate seats, route validation, defensive copy | 6 | 6 | 0 | 0 |
| `com.railway.domain.MoneyTest` | Exact paise storage, immutability, `allocate()`, currency mismatch, negative fare rejection | 5 | 5 | 0 | 0 |
| `com.railway.domain.TypedIdTest` | Same-type ID equality, cross-type inequality, blank/null rejection | 3 | 3 | 0 | 0 |
| `com.railway.domain.BookingInvariantTest` | Confirmed booking seat requirement, negative fare rejection, defensive copy | 3 | 3 | 0 | 0 |
| `com.railway.allocator.SequentialSeatAllocatorTest` | Shared `SeatAllocatorContractTest` (5 contract tests) | 5 | 5 | 0 | 0 |
| `com.railway.allocator.PreferenceBasedSeatAllocatorTest` | Shared `SeatAllocatorContractTest` (5) + preference prioritization (1) | 6 | 6 | 0 | 0 |
| `com.railway.service.BookingServiceTest` | Book/cancel/rebook, repeated cancel rejection, unknown PNR, seat exhaustion, PNR uniqueness | 4 | 4 | 0 | 0 |
| `com.railway.service.RepositoryTest` | Train search & route lookup, duplicate PNR rejection | 2 | 2 | 0 | 0 |

*(Note: `PassengerTest` includes parameterized test cases expanding to 16 executions. Total Part 1 test executions: **50**; combined suite across Parts 1 + 2 + 3: **104**.)*

## Commands

```bash
# Run Part 1 tests only
mvn test -Dtest="com.railway.domain.*,com.railway.allocator.*,com.railway.service.*"

# Run full project test suite (Parts 1 + 2 + 3)
mvn clean test
```

Reports are written to `target/surefire-reports/`.
