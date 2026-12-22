# ADR-011: Targeted Database Indexing & Partial Unique Index

- **Status:** Accepted
- **Context:** Primary access patterns filter by `pnr`, `(train_id, journey_date, status)`, `passenger_id`, `outbox_events(processing_status, created_at)`, and active seat allocations.
- **Problem:** Keep lookups O(log N) and enforce active-seat uniqueness while still allowing cancelled seats to be rebooked.
- **Decision:** Define composite B-tree indexes (`idx_bookings_train_date_status`, `idx_seats_train_class_status`, `idx_outbox_poll`) plus a PostgreSQL **partial unique index** `uq_booking_seats_active_seat_pg ON booking_seats(train_id, journey_date, seat_pk) WHERE is_active = TRUE` (mirrored portably by `active_allocation_key`).
- **Alternatives Considered:** Indexing every column or relying solely on application-level checks.
- **Rejected Alternative:** Unindexed scans or application-only uniqueness.
- **Reason for Rejection:** Over-indexing slows writes (`bookings`/`seats`); application-only checks fail under concurrent threads or direct SQL access.
- **Cost and Trade-offs:** Small write overhead per index maintained on `bookings`/`booking_seats`.
- **Consequences:** Cancelled rows release `active_allocation_key` (`NULL`), permitting safe rebooking while strictly blocking concurrent active duplicates.
