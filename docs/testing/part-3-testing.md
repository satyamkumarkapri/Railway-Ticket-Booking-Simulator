# Part 3 — Testing and Quality Assurance

Part 3 is verified under `src/test/java/com/railway/infrastructure/` using JUnit 5, Spring Boot Test, Spring Security Test, ArchUnit, Testcontainers PostgreSQL, and Zonky Embedded PostgreSQL:

- `ArchitectureBoundaryTest` (4 tests): Domain purity, service/payment isolation from infrastructure, no JPA entity leakage, cycle-free infrastructure subpackages.
- `PostgresRepositoryCrudIntegrationTest` (3 tests): Flyway migrations + JPA repository adapters.
- `PostgresConcurrencyAndLockingTest` (5 tests): 12-thread single-seat contention, duplicate active seat rejection, optimistic `@Version` conflict detection, pessimistic `SELECT ... FOR UPDATE` serialization.
- `TransactionalAndIsolationPostgresTest` (3 tests): ACID rollback verification, commit + outbox atomicity, PostgreSQL isolation anomalies (Dirty Read, Non-Repeatable Read, Phantom Read, Lost Update, Write Skew).
- `OutboxPersistenceAndRecoveryTest` (2 tests): Mid-batch crash recovery and idempotent consumer deduplication.
- `ReportExportImportIntegrationTest` (1 test): Schema-versioned CSV/JSON export/import & PII masking.
- `SecurityAndActuatorIntegrationTest` (4 tests): RBAC auth, Actuator health/metrics.
- `ThreadSafetyAndJmmTest` (4 tests): JMM showcase & `@MutableStateClassification` audit.

```bash
mvn clean verify
```
