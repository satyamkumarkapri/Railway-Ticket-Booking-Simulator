# 3. Booking Aggregate Class Diagram

```mermaid
classDiagram
    class Booking {
        <<Aggregate Root>>
        -BookingId bookingId
        -PNR pnr
        -Passenger passenger
        -Train train
        -TravelClass travelClass
        -LocalDate journeyDate
        -List~Seat~ selectedSeats
        -Money totalFare
        -BookingStatus status
        +createPending(...) Booking
        +rehydrate(...) Booking
        +confirm() void
        +cancel() List~Seat~
        +markFailed(String) List~Seat~
        +updateFare(Money) void
    }
    class Ticket {
        <<Immutable Snapshot>>
        -TicketId ticketId
        -PNR pnr
        -List~SeatId~ seatIds
        -Money totalFare
        +fromConfirmedBooking(Booking) Ticket
    }
    class BookingSeatEntity {
        <<Persistence Link>>
        -Long bookingSeatId
        -String bookingId
        -String seatPk
        -LocalDate journeyDate
        -boolean active
        -String activeAllocationKey
        +release(Instant) void
    }
    class BookingRepository {
        <<Port>>
        +save(Booking) Booking
        +findByPnr(PNR) Optional~Booking~
        +findActiveBookings(TrainId, LocalDate) List~Booking~
    }
    class JpaBookingRepositoryAdapter {
        <<Infrastructure Adapter>>
        -BookingJpaRepository bookingJpa
        -BookingSeatJpaRepository bookingSeatJpa
        -SeatJpaRepository seatJpa
        -TicketJpaRepository ticketJpa
    }

    Booking "1" --> "0..1" Ticket : issues on confirm
    BookingRepository <|.. JpaBookingRepositoryAdapter
    JpaBookingRepositoryAdapter ..> Booking : maps via BookingMapper
    JpaBookingRepositoryAdapter --> BookingSeatEntity : enforces unique active seat
```
