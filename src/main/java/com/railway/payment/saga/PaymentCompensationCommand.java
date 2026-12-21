package com.railway.payment.saga;

import com.railway.allocator.SeatAllocator;
import com.railway.domain.enums.BookingStatus;
import com.railway.domain.model.Booking;
import com.railway.domain.model.Seat;
import com.railway.repository.BookingRepository;
import com.railway.validation.Contract;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * Compensating Command releasing reserved seats and marking a pending Part 1 {@link Booking}
 * as {@code FAILED} when payment is definitively confirmed as failed.
 */
public class PaymentCompensationCommand {

    private static final Logger log = LoggerFactory.getLogger(PaymentCompensationCommand.class);

    private final Booking booking;
    private final SeatAllocator seatAllocator;
    private final BookingRepository bookingRepository;
    private final String failureReason;

    public PaymentCompensationCommand(Booking booking,
                                      SeatAllocator seatAllocator,
                                      BookingRepository bookingRepository,
                                      String failureReason) {
        this.booking = Contract.requireNonNull(booking, "booking");
        this.seatAllocator = Contract.requireNonNull(seatAllocator, "seatAllocator");
        this.bookingRepository = Contract.requireNonNull(bookingRepository, "bookingRepository");
        this.failureReason = (failureReason == null || failureReason.isBlank())
                ? "Payment failed" : failureReason.trim();
    }

    public List<Seat> execute() {
        if (booking.getStatus() == BookingStatus.FAILED || booking.getStatus() == BookingStatus.CANCELLED) {
            return List.of();
        }
        List<Seat> releasedSeats = booking.markFailed(failureReason);
        seatAllocator.releaseSeats(booking.getTrain(), releasedSeats);
        bookingRepository.save(booking);
        log.warn("Compensation executed for booking {}: released {} seat(s). Reason: {}",
                booking.getBookingId(), releasedSeats.size(), failureReason);
        return releasedSeats;
    }
}
