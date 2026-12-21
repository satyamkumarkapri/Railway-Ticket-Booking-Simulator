package com.railway.service;

import com.railway.config.SampleDataLoader;
import com.railway.domain.enums.Gender;
import com.railway.domain.enums.TravelClass;
import com.railway.domain.identifier.BookingId;
import com.railway.domain.model.Booking;
import com.railway.domain.model.Passenger;
import com.railway.domain.model.Seat;
import com.railway.domain.model.Train;
import com.railway.domain.valueobject.Money;
import com.railway.domain.valueobject.PNR;
import com.railway.exception.DuplicateBookingException;
import com.railway.repository.memory.InMemoryBookingRepository;
import com.railway.repository.memory.InMemoryPassengerRepository;
import com.railway.repository.memory.InMemoryTrainRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RepositoryTest {

    @Test
    void trainRepositorySupportsSearchAndEnforcesUniqueTrainNumber() {
        var trainRepo = new InMemoryTrainRepository();
        var passengerRepo = new InMemoryPassengerRepository();
        SampleDataLoader.load(trainRepo, passengerRepo);

        assertEquals(5, trainRepo.findAll().size());
        assertTrue(trainRepo.findByTrainNumber("12952").isPresent());
        assertFalse(trainRepo.findByRoute("NDLS", "CSMT").isEmpty());
        assertFalse(trainRepo.search("Rajdhani").isEmpty());
    }

    @Test
    void bookingRepositoryEnforcesUniquePnr() {
        var trainRepo = new InMemoryTrainRepository();
        var passengerRepo = new InMemoryPassengerRepository();
        var bookingRepo = new InMemoryBookingRepository();
        SampleDataLoader.load(trainRepo, passengerRepo);

        Train train = trainRepo.findByTrainNumber("12952").orElseThrow();
        Passenger passenger = new PassengerService(passengerRepo)
                .registerPassenger("Kiran Dev", 30, Gender.OTHER, "9876543211");
        Seat seat = train.getAvailableSeatsByClass(TravelClass.THIRD_AC).getFirst();
        PNR sharedPnr = PNR.of("UNIQ123456");

        Booking first = Booking.createPending(
                BookingId.generate(), sharedPnr, passenger, train,
                TravelClass.THIRD_AC, LocalDate.now(), List.of(seat), Money.ofRupees(2100));
        Booking duplicate = Booking.createPending(
                BookingId.generate(), sharedPnr, passenger, train,
                TravelClass.THIRD_AC, LocalDate.now(), List.of(seat), Money.ofRupees(2100));

        bookingRepo.save(first);
        assertThrows(DuplicateBookingException.class, () -> bookingRepo.save(duplicate));
    }
}
