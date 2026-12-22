# ADR-002: Modular Monolith over Microservices

- **Status:** Accepted
- **Context:** The project spans 8 bounded contexts (Booking, Train Management, Seat Inventory, Pricing, Payment, Refund, Notification, Reporting) developed by three contributors.
- **Problem:** Determine deployment and runtime packaging topology.
- **Decision:** Build a **Modular Monolith** with strict package boundaries, interface-driven ports, and ArchUnit fitness functions (`ArchitectureBoundaryTest`).
- **Alternatives Considered:** Microservices from day one (8 separate Spring Boot services + Kafka/gRPC).
- **Rejected Alternative:** Microservices from day one.
- **Reason for Rejection:** Premature distribution introduces network latency, distributed transaction complexity, operational overhead, and deployment coupling before load metrics justify extraction.
- **Cost and Trade-offs:** All modules share one JVM and PostgreSQL instance; developers must respect module boundaries (enforced by ArchUnit).
- **Consequences:** Fast local development, ACID local transactions (`booking` + `outbox_events`), and clear numeric extraction triggers documented in `docs/capacity-estimation/capacity-estimation.md`.
