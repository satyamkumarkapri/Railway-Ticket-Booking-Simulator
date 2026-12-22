# Database Schema & Migrations

- `src/main/resources/db/migration/` (and `db/migration/`): Flyway SQL migrations executed automatically on application startup and integration tests:
  - `V1__initial_schema.sql`: Creates all 15+ normalized tables (`stations`, `passengers`, `trains`, `train_base_fares`, `train_routes`, `coaches`, `seats`, `bookings`, `booking_seats`, `tickets`, `payments`, `refunds`, `transactions`, `outbox_events`, `processed_events`, `idempotency_records`, `audit_logs`) with PKs, FKs, CHECK constraints, UNIQUE constraints, and indexes.
  - `V2__seed_sample_data.sql`: Seeds sample stations, trains, routes, coaches, seats, base fares, and passengers matching `SampleDataLoader`.
- `db/schema.sql`: Standalone PostgreSQL reference DDL including the PostgreSQL partial unique index (`uq_booking_seats_active_seat_pg ... WHERE is_active = TRUE`) and regex CHECK constraints.
- `db/sample-data.sql`: Standalone PostgreSQL `ON CONFLICT DO NOTHING` seed script mounted by `docker-compose.yml`.

## Monetary Invariant
All financial columns (`fare_paise`, `total_fare_paise`, `amount_paise`, `refunded_amount_paise`, `gross_requested_paise`, `cancellation_charge_paise`, `net_refund_paise`) are stored strictly as `BIGINT` minor units (paise). Zero `FLOAT` or `DOUBLE` columns exist.
