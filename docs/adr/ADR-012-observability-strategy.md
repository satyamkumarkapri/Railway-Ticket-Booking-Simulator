# ADR-012: Observability Strategy (Micrometer, Actuator & Correlation MDC)

- **Status:** Accepted
- **Context:** Concurrency conflicts, outbox lag, HikariCP pool pressure, and payment failures must be visible in production without leaking PII.
- **Problem:** Establish consistent metrics, health probes, and log correlation across synchronous and asynchronous execution.
- **Decision:** Use **Spring Boot Actuator** (`/actuator/health`, `/actuator/info`, `/actuator/metrics`, `/actuator/prometheus`), **Micrometer** (`RailwayMetrics` tracking all 8 KPIs), custom `RailwayHealthIndicator`, and **SLF4J MDC** (`CorrelationIdFilter` + `CorrelationContext`) with `PiiMaskingUtil`.
- **Alternatives Considered:** Ad-hoc `System.out.println` logging or uninstrumented services.
- **Rejected Alternative:** Unstructured console logging without correlation IDs.
- **Reason for Rejection:** Impossible to trace multi-step booking -> payment -> outbox flows or alert on latency/conflict spikes.
- **Cost and Trade-offs:** Minimal memory/CPU overhead for Micrometer timers and counters; requires `ADMIN` RBAC protection on `/actuator/metrics` and `/api/v1/metrics/summary`.
- **Consequences:** Real-time visibility verified by `SecurityAndActuatorIntegrationTest` and Infrastructure Console Option 12.
