package com.railway.infrastructure.persistence.mapper;

import com.railway.domain.identifier.BookingId;
import com.railway.domain.model.Booking;
import com.railway.domain.model.Passenger;
import com.railway.domain.model.Seat;
import com.railway.domain.model.Train;
import com.railway.domain.valueobject.Money;
import com.railway.domain.valueobject.PNR;
import com.railway.infrastructure.persistence.entity.BookingEntity;
import com.railway.infrastructure.persistence.entity.BookingSeatEntity;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Currency;
import java.util.List;

@Component
public class BookingMapper {

    public Booking toDomain(BookingEntity entity, Passenger passenger, Train train, List<Seat> allocatedSeats) {
        return Booking.rehydrate(
                BookingId.of(entity.getBookingId()),
                PNR.of(entity.getPnr()),
                passenger,
                train,
                entity.getTravelClass(),
                entity.getJourneyDate(),
                entity.getBookingDate(),
                allocatedSeats,
                Money.ofMinorUnits(entity.getTotalFarePaise(), Currency.getInstance(entity.getCurrency())),
                entity.getStatus(),
                entity.getCancelledAt(),
                entity.getFailureReason()
        );
    }

    public BookingEntity toNewEntity(Booking booking) {
        return new BookingEntity(
                booking.getBookingId().value(),
                booking.getPnr().value(),
                booking.getPassenger().getPassengerId().value(),
                booking.getTrain().getTrainId().value(),
                booking.getTravelClass(),
                booking.getJourneyDate(),
                booking.getBookingDate(),
                booking.getTotalFare().getAmountInPaise(),
                booking.getTotalFare().getCurrency().getCurrencyCode(),
                booking.getStatus(),
                booking.getCancelledAt(),
                booking.getFailureReason()
        );
    }

    public BookingSeatEntity toSeatAllocationEntity(Booking booking, Seat seat, Instant now) {
        String trainId = booking.getTrain().getTrainId().value();
        String seatPk = trainId + ":" + seat.getSeatId().value();
        return new BookingSeatEntity(
                booking.getBookingId().value(),
                trainId,
                seatPk,
                seat.getSeatId().value(),
                booking.getJourneyDate(),
                now
        );
    }
}
