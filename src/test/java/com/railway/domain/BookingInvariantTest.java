package com.railway.domain;

import com.railway.config.SampleDataLoader;
import com.railway.domain.enums.BookingStatus;
import com.railway.domain.enums.TravelClass;
import com.railway.domain.identifier.BookingId;
import com.railway.domain.model.Booking;
import com.railway.domain.model.Passenger;
import com.railway.domain.model.Seat;
import com.railway.domain.model.Train;
import com.railway.domain.valueobject.Money;
import com.railway.domain.valueobject.PNR;
import com.railway.exception.InvalidBookingStateException;
import com.railway.exception.InvalidMoneyOperationException;
import com.railway.repository.memory.InMemoryPassengerRepository;
import com.railway.repository.memory.InMemoryTrainRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BookingInvariantTest {

    @Test
    void confirmedBookingMustHaveAtLeastOneSeat() {
        var trains = new InMemoryTrainRepository();
        var passengers = new InMemoryPassengerRepository();
        SampleDataLoader.load(trains, passengers);
        Train train = trains.findByTrainNumber("12952").orElseThrow();
        Passenger passenger = passengers.findAll().getFirst();

        Booking emptyPending = Booking.createPending(
                BookingId.generate(), PNR.of("ABCDE12345"), passenger, train,
                TravelClass.THIRD_AC, LocalDate.now(), List.of(), Money.ofRupees(2100)
        );

        assertThrows(InvalidBookingStateException.class, emptyPending::confirm);
    }

    @Test
    void rejectNegativeFareOnBooking() {
        var trains = new InMemoryTrainRepository();
        var passengers = new InMemoryPassengerRepository();
        SampleDataLoader.load(trains, passengers);
        Train train = trains.findByTrainNumber("12952").orElseThrow();
        Passenger passenger = passengers.findAll().getFirst();
        Seat seat = train.getAvailableSeatsByClass(TravelClass.THIRD_AC).getFirst();

        assertThrows(InvalidMoneyOperationException.class, () -> Booking.createPending(
                BookingId.generate(), PNR.of("ABCDE12345"), passenger, train,
                TravelClass.THIRD_AC, LocalDate.now(), List.of(seat), Money.ofPaise(-100)
        ));
    }

    @Test
    void selectedSeatsGetterReturnsDefensiveCopy() {
        var trains = new InMemoryTrainRepository();
        var passengers = new InMemoryPassengerRepository();
        SampleDataLoader.load(trains, passengers);
        Train train = trains.findByTrainNumber("12952").orElseThrow();
        Passenger passenger = passengers.findAll().getFirst();
        Seat seat = train.getAvailableSeatsByClass(TravelClass.THIRD_AC).getFirst();
        seat.reserve();

        Booking booking = Booking.createPending(
                BookingId.generate(), PNR.of("ABCDE12345"), passenger, train,
                TravelClass.THIRD_AC, LocalDate.now(), List.of(seat), Money.ofRupees(2100)
        );
        booking.confirm();

        assertEquals(BookingStatus.CONFIRMED, booking.getStatus());
        List<Seat> copy = booking.getSelectedSeats();
        assertThrows(UnsupportedOperationException.class, copy::clear);
        assertEquals(1, booking.getSelectedSeats().size());
    }
}
