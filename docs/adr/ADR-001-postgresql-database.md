# ADR-001: PostgreSQL as Primary Relational Database

- **Status:** Accepted
- **Context:** Railway ticket booking requires strict ACID transactions, unique seat allocation enforcement, row-level locking (`SELECT ... FOR UPDATE`), MVCC isolation semantics, and exact integer currency storage (`BIGINT`).
- **Problem:** Choose a durable datastore for Parts 1, 2, and 3 that guarantees zero double-bookings under high concurrency.
- **Decision:** Use **PostgreSQL** (`postgres:16-alpine` in Docker Compose; real PostgreSQL via Testcontainers/EmbeddedPostgres in tests).
- **Alternatives Considered:** MySQL 8, MongoDB, H2 in production.
- **Rejected Alternative:** MongoDB (NoSQL) and H2 (in-memory/file).
- **Reason for Rejection:** MongoDB lacks multi-table relational foreign keys, SQL check constraints, and partial unique indexes (`WHERE is_active = TRUE`) across `bookings` and `booking_seats`. H2 is unsuitable for production concurrency and lacks PostgreSQL's `FOR UPDATE SKIP LOCKED` and MVCC SSI semantics.
- **Cost and Trade-offs:** Requires schema migrations (`Flyway`) and disciplined connection pool sizing (`HikariCP`); horizontal write scaling requires read replicas/partitioning before sharding.
- **Consequences:** All 15+ tables enforce invariants at the database layer (`CHECK`, `UNIQUE`, `FK`, `BIGINT` paise), backed by `V1__initial_schema.sql` and `V2__seed_sample_data.sql`.
