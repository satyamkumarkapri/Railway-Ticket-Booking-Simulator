# Capacity Estimation & Scalability Plan (50x Load Scenario)

## 1. Baseline vs. 50x Load Assumptions & Calculations

### Baseline Normal Load (1x)
- **Daily Active Users (DAU):** `100,000 users/day`
- **Seat Search / Availability Reads:** `10 searches/user/day` = `1,000,000 reads/day`
  - Average QPS = `1,000,000 / 86,400` ≈ **11.6 req/s**
- **Bookings per Day:** `25,000 bookings/day` (25% conversion)
  - Average booking writes = `25,000 / 86,400` ≈ **0.29 req/s**
- **Peak Factor (Tatkal / morning rush window):** `8x` average traffic

### 50x Target Load Calculations
1. **Daily Users:** `100,000 × 50` = **5,000,000 users/day**
2. **Seat Search Requests:** `5,000,000 × 10` = `50,000,000 reads/day`
   - Average QPS = `50,000,000 / 86,400` ≈ **579 req/s**
   - Peak QPS (`8x`) = `579 × 8` ≈ **4,630 search req/s**
3. **Booking Requests per Second:**
   - Daily bookings = `25,000 × 50` = `1,250,000 bookings/day`
   - Average booking TPS = `1,250,000 / 86,400` ≈ **14.5 req/s**
   - Peak booking TPS (`8x` rush) = `14.5 × 8` ≈ **116 booking req/s**
4. **Payment Requests per Second:**
   - Assuming `1.2` payment attempts per booking (retries + failed cards):
   - Average = `14.5 × 1.2` ≈ **17.4 req/s**; Peak = `116 × 1.2` ≈ **139 payment req/s**
5. **Database Writes per Second (Peak):**
   Each confirmed booking writes:
   - `1` `bookings` insert + `2` `booking_seats` inserts + `2` `seats` updates + `1` `tickets` insert + `1` `payments` insert/update + `1` `idempotency_records` insert/update + `1` `transactions` insert + `3` `outbox_events` inserts ≈ `12` row writes/booking.
   - Peak DB write operations = `116 × 12` ≈ **1,392 writes/sec** (plus outbox relay updates ≈ **1,740 writes/sec**).
6. **Peak Concurrent Users:**
   - Using Little's Law (`L = λ × W`): at `4,630` read req/s + `116` write req/s (`4,746 req/s`) with average session think/render window `W = 3s` across active checkout flows:
   - Active concurrent HTTP requests (`W = 0.05s` backend): ~`240` active requests; active user sessions (`W = 10s` interactive window): ~`47,500` concurrent users.
7. **Storage Requirements (Annual at 50x):**
   - `1,250,000 bookings/day × 365` = `456.25M bookings/year`
   - Per booking footprint across `bookings` (~300 B) + `booking_seats` (2 × 200 B) + `tickets` (~400 B) + `payments` (~350 B) + `transactions` (~250 B) + `outbox_events` (3 × 300 B) + indexes (~40% overhead) ≈ **3.5 KB/booking**
   - Annual growth: `456.25M × 3.5 KB` ≈ **1.60 TB/year** (plus ~200 GB/year for `audit_logs`).
8. **HikariCP Connection Pool Sizing:**
   - PostgreSQL rule of thumb per app node: `connections = (CPU_cores × 2) + effective_spindle_count`.
   - For an 8-vCPU DB primary with NVMe SSD: optimal active DB pool across all app instances ≈ `20–32` connections (Wait-free short transactions ~5ms/TX yields `32 / 0.005s` = **6,400 TX/s** capacity, comfortably covering `116–250` peak booking TX/s).
   - With `4` stateless app nodes: `maximum-pool-size = 8` per node (total `32` connections; `20` configured for single-node dev).

---

## 2. Targeted Scalability Evaluations (No Speculative Infrastructure)

### A. Caching (Justified for Read-Heavy Static Reference Data)
- **What to cache:** `stations`, `trains` schedules, `train_routes`, `train_base_fares` (almost never mutate; `4,630` peak search QPS).
- **What NOT to cache as source-of-truth:** `seats.status` or active seat availability during checkout — stale cache causes booking failures and false availability. Use authoritative PostgreSQL row locks/CAS.
- **Trigger:** Add in-process Caffeine cache (TTL 5 min) first; introduce Redis only when cross-node search read QPS exceeds DB read capacity (>2,000 QPS on primary).

### B. Database Indexing (Implemented in `V1__initial_schema.sql` & `db/schema.sql`)
- `idx_bookings_pnr` (`bookings(pnr)`) — O(log N) PNR lookup
- `idx_bookings_train_date_status` (`bookings(train_id, journey_date, status)`) — active journey conflict & occupancy queries
- `idx_bookings_passenger` (`bookings(passenger_id)`) — passenger booking history
- `idx_bookings_status` (`bookings(status)`) — reporting & reconciliation scans
- `uq_booking_seats_active_seat_pg` (partial unique index `WHERE is_active = TRUE`) — atomic duplicate seat prevention
- `idx_outbox_poll` (`outbox_events(processing_status, created_at)`) — fast `FOR UPDATE SKIP LOCKED` relay scans

### C. Database Scaling Path
1. **Stage 1 (0–10x load):** Single PostgreSQL primary + HikariCP + partial/composite indexes.
2. **Stage 2 (10x–30x load):** Add 1–2 PostgreSQL streaming **Read Replicas** for route search, booking history, and CSV reporting (`@Transactional(readOnly = true)`).
3. **Stage 3 (30x–50x+ load):** **Range-partition** `bookings`, `booking_seats`, `transactions`, `outbox_events`, and `audit_logs` monthly by `journey_date` / `created_at` so hot indexes stay in RAM (`shared_buffers`).
4. **Sharding (only if > 5,000 writes/sec or > 5 TB hot active data):** Partition by `train_id` / `journey_date` only when vertical scaling + partitioning saturate primary WAL IOPS.

### D. Queue-Based Processing
- Implemented today via **Transactional Outbox (`outbox_events`) + `BoundedAsyncExecutor` + `BackgroundAuditAndNotificationWorker`** so notifications, audit logs, and CSV exports run asynchronously off the critical booking transaction path.
- Migrate the outbox relay target from in-process `NotificationDispatcher` to Kafka/RabbitMQ only when external downstream consumers require independent scaling.

---

## 3. Numeric Triggers to Evolve from Modular Monolith to Extracted Services

Do **not** split into microservices prematurely. Extract a bounded context only when measurable thresholds are breached:
1. **Payment / Refund Service Extraction:** Extract when payment gateway wait/reconciliation traffic exceeds **250 req/s** or requires independent PCI-DSS network isolation/deployment cadence from ticketing.
2. **Reporting / Analytics Service Extraction:** Extract when analytical report queries consume **> 25% of primary DB CPU/IOPS** even after routing to a read replica.
3. **Notification Service Extraction:** Extract when outbox delivery backlog sustains **> 5,000 pending events for > 5 minutes** or needs dedicated multi-channel provider rate-limiting (SMS/Email/Push).
4. **Seat Inventory Partitioning:** Extract or shard when single-train Tatkal lock contention pushes `p99` booking DB transaction latency above **150 ms**.
