# ADR-010: HikariCP Connection Pool Sizing

- **Status:** Accepted
- **Context:** Database connections are expensive server-side PostgreSQL backend processes; external payment gateway calls can take seconds.
- **Problem:** Size HikariCP cleanly to prevent connection exhaustion and context-switching thrashing.
- **Decision:** Configure HikariCP with `maximum-pool-size: 20`, `minimum-idle: 5`, `connection-timeout: 5000ms`, `leak-detection-threshold: 10000ms`, `spring.jpa.open-in-view: false`, and execute external payment gateway calls **outside** DB transactions (`TX1 -> Gateway -> TX2`).
- **Alternatives Considered:** Huge pools (`maximum-pool-size: 200`) or `open-in-view: true`.
- **Rejected Alternative:** Oversized pools and Open Session in View.
- **Reason for Rejection:** Oversized pools degrade PostgreSQL throughput due to lock/CPU contention; `open-in-view: true` holds connections across HTTP rendering and external I/O.
- **Cost and Trade-offs:** Requires explicit eager/service-layer loading inside `@Transactional(readOnly = true)` methods.
- **Consequences:** Predictable pool saturation behavior monitored via `railway.db.pool.*` Micrometer gauges.
