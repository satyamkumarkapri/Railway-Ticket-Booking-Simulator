# 6. Concurrent Seat Booking Sequence Diagram

```mermaid
sequenceDiagram
    actor ThreadA as User Thread A
    actor ThreadB as User Thread B
    participant Coord as ConcurrentBookingCoordinator
    participant CAS as AtomicSeatAllocatorService
    participant DB as PostgreSQL (seats + booking_seats)

    par Simultaneous contention for seat A1-1
        ThreadA->>Coord: book seat A1-1
        ThreadB->>Coord: book seat A1-1
    end
    ThreadA->>CAS: tryReserveSeatAtomically("TRN-12952:A1-1")
    ThreadB->>CAS: tryReserveSeatAtomically("TRN-12952:A1-1")
    CAS->>DB: UPDATE seats SET status='RESERVED', version=version+1 WHERE seat_pk=? AND status='AVAILABLE'
    DB-->>ThreadA: 1 row updated (WINNER)
    DB-->>ThreadB: 0 rows updated (CONFLICT)
    ThreadB-->>Coord: Rejected (metrics.recordConcurrentConflict())
    ThreadA->>DB: INSERT bookings + booking_seats (unique active_allocation_key)
    DB-->>ThreadA: Committed (CONFIRMED)
```
