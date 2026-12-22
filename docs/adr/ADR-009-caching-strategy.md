# ADR-009: Selective Caching Strategy

- **Status:** Accepted
- **Context:** Under 50x load, seat/train search queries (~4,630 peak req/s) vastly outnumber booking writes (~116 peak req/s).
- **Problem:** Decide what data may be cached without risking double-booked or stale seat inventory.
- **Decision:** Restrict caching strictly to **immutable/static reference metadata** (`stations`, `trains` schedules, `train_routes`, `train_base_fares`). Never serve seat allocation checks from a cache.
- **Alternatives Considered:** Write-through Redis cache for seat availability.
- **Rejected Alternative:** Caching live `seats.status` as source of truth.
- **Reason for Rejection:** Cache invalidation races between booking commits and cache updates lead to phantom availability and failed checkouts.
- **Cost and Trade-offs:** Seat availability queries hit indexed PostgreSQL (`idx_seats_train_class_status`) or read replicas.
- **Consequences:** Zero stale seat allocations; clear path to Caffeine/Redis for static train metadata when read QPS demands it.
