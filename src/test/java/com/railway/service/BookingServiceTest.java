package com.railway.service;

import com.railway.config.AppConfig;
import com.railway.domain.enums.BookingStatus;
import com.railway.domain.enums.Gender;
import com.railway.domain.enums.SeatStatus;
import com.railway.domain.enums.TravelClass;
import com.railway.domain.identifier.SeatId;
import com.railway.domain.model.Booking;
import com.railway.domain.model.Passenger;
import com.railway.domain.model.Train;
import com.railway.domain.valueobject.PNR;
import com.railway.domain.valueobject.SeatPreference;
import com.railway.exception.BookingNotFoundException;
import com.railway.exception.InvalidBookingStateException;
import com.railway.exception.SeatUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class BookingServiceTest {

    private AppConfig config;
    private BookingService bookingService;
    private Passenger passenger;

    @BeforeEach
    void setUp() {
        config = new AppConfig();
        bookingService = config.getBookingService();
        passenger = config.getPassengerService()
                .registerPassenger("Ananya Rao", 27, Gender.FEMALE, "9876501234");
    }

    @Test
    void bookCancelAndRebookReleasedSeats() {
        Train train = config.getTrainService().getTrainByNumber("12952");
        long initialAvailable = train.countAvailableSeats(TravelClass.FIRST_AC);

        BookingConfirmation confirmation = bookingService.bookTicket(new BookingRequest(
                "12952", TravelClass.FIRST_AC, 2, SeatPreference.any(), passenger, LocalDate.now()
        ));

        Booking booked = confirmation.booking();
        assertEquals(BookingStatus.CONFIRMED, booked.getStatus());
        assertEquals(2, booked.getSelectedSeats().size());
        assertEquals(initialAvailable - 2, train.countAvailableSeats(TravelClass.FIRST_AC));

        List<SeatId> allocatedIds = booked.getSelectedSeats().stream().map(s -> s.getSeatId()).toList();
        for (SeatId id : allocatedIds) {
            assertEquals(SeatStatus.BOOKED, train.findSeat(id).orElseThrow().getStatus());
        }

        // Cancel booking
        Booking cancelled = bookingService.cancelBooking(booked.getPnr());
        assertEquals(BookingStatus.CANCELLED, cancelled.getStatus());
        assertTrue(cancelled.getSelectedSeats().isEmpty());
        assertEquals(initialAvailable, train.countAvailableSeats(TravelClass.FIRST_AC));

        // Rebook released seats
        BookingConfirmation rebooked = bookingService.bookTicket(new BookingRequest(
                "12952", TravelClass.FIRST_AC, 2, SeatPreference.any(), passenger, LocalDate.now()
        ));
        assertEquals(BookingStatus.CONFIRMED, rebooked.booking().getStatus());
        assertEquals(initialAvailable - 2, train.countAvailableSeats(TravelClass.FIRST_AC));
    }

    @Test
    void rejectRepeatedCancellationAndUnknownPnr() {
        BookingConfirmation confirmation = bookingService.bookTicket(new BookingRequest(
                "12639", TravelClass.CHAIR_CAR, 1, SeatPreference.any(), passenger, LocalDate.now()
        ));
        PNR pnr = confirmation.booking().getPnr();

        bookingService.cancelBooking(pnr);
        assertThrows(InvalidBookingStateException.class, () -> bookingService.cancelBooking(pnr));
        assertThrows(BookingNotFoundException.class, () -> bookingService.cancelBooking(PNR.of("ZZZZZ99999")));
    }

    @Test
    void rejectBookingWhenSeatsUnavailable() {
        // 12017 has 4 SECOND_AC seats total
        bookingService.bookTicket(new BookingRequest(
                "12017", TravelClass.SECOND_AC, 4, SeatPreference.any(), passenger, LocalDate.now()
        ));

        assertThrows(SeatUnavailableException.class, () -> bookingService.bookTicket(new BookingRequest(
                "12017", TravelClass.SECOND_AC, 1, SeatPreference.any(), passenger, LocalDate.now()
        )));
    }

    @Test
    void generatedPnrsAreUnique() {
        Set<PNR> pnrs = new HashSet<>();
        for (int i = 0; i < 6; i++) {
            BookingConfirmation confirmation = bookingService.bookTicket(new BookingRequest(
                    "12302", TravelClass.THIRD_AC, 1, SeatPreference.any(), passenger, LocalDate.now()
            ));
            assertTrue(pnrs.add(confirmation.booking().getPnr()), "Duplicate PNR generated");
        }
        assertEquals(6, pnrs.size());
    }
}
