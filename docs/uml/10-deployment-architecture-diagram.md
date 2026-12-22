# 10. Deployment Architecture Diagram

```mermaid
flowchart TB
    Users["Users / Operators / Admins"] --> LB["HTTPS Reverse Proxy / Load Balancer"]
    LB --> App1["Railway Monolith Node 1\n(Java 21, Spring Boot, HikariCP max=8)"]
    LB --> App2["Railway Monolith Node 2\n(Java 21, Spring Boot, HikariCP max=8)"]

    App1 --> PGPrimary[("PostgreSQL 16 Primary\nFlyway Schema, ACID Locks, Outbox")]
    App2 --> PGPrimary
    PGPrimary -.->|Streaming Replication| PGReplica[("PostgreSQL Read Replica\nSearch & Reports")]

    App1 --> PSP["External Payment Gateway"]
    App2 --> PSP

    App1 --> Prom["Actuator / Micrometer Metrics"]
    App2 --> Prom
    Prom --> Obs["Prometheus / Grafana / Structured Logs"]
```
