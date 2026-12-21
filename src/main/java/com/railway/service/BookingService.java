package com.railway.service;

import com.railway.allocator.AllocationResult;
import com.railway.allocator.SeatAllocator;
import com.railway.domain.enums.BookingStatus;
import com.railway.domain.identifier.BookingId;
import com.railway.domain.identifier.SeatId;
import com.railway.domain.model.Booking;
import com.railway.domain.model.Seat;
import com.railway.domain.model.Ticket;
import com.railway.domain.model.Train;
import com.railway.domain.valueobject.Money;
import com.railway.domain.valueobject.PNR;
import com.railway.exception.BookingNotFoundException;
import com.railway.exception.DuplicateBookingException;
import com.railway.exception.InvalidBookingStateException;
import com.railway.exception.SeatUnavailableException;
import com.railway.exception.TrainNotFoundException;
import com.railway.repository.BookingRepository;
import com.railway.repository.TrainRepository;
import com.railway.validation.Contract;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Application Service orchestrating the complete Booking and Cancellation Lifecycle.
 * <p>
 * <b>Booking Lifecycle:</b>
 * <ol>
 *     <li>Validate request and resolve target {@link Train}.</li>
 *     <li>Reserve eligible seats via {@link SeatAllocator}.</li>
 *     <li>Guard against duplicate active seat allocation for the same train and journey date.</li>
 *     <li>Calculate total fare via {@link FareCalculator} (using immutable {@link Money}).</li>
 *     <li>Generate a unique {@link PNR} via {@link PnrGenerator}.</li>
 *     <li>Create {@link Booking} in {@code PENDING} state, confirm it to {@code CONFIRMED}.</li>
 *     <li>Persist booking and issue an immutable {@link Ticket}.</li>
 * </ol>
 * <b>Cancellation Lifecycle:</b>
 * <ol>
 *     <li>Lookup booking by {@link PNR}.</li>
 *     <li>Verify booking exists and is not already cancelled/failed.</li>
 *     <li>Transition booking to {@code CANCELLED} and clear attached seats.</li>
 *     <li>Release seats back to {@code AVAILABLE} via {@link SeatAllocator}.</li>
 * </ol>
 */
public class BookingService {

    private final TrainRepository trainRepository;
    private final BookingRepository bookingRepository;
    private final SeatAllocator seatAllocator;
    private final PnrGenerator pnrGenerator;
    private final FareCalculator fareCalculator;

    public BookingService(TrainRepository trainRepository,
                          BookingRepository bookingRepository,
                          SeatAllocator seatAllocator,
                          PnrGenerator pnrGenerator,
                          FareCalculator fareCalculator) {
        this.trainRepository = Contract.requireNonNull(trainRepository, "trainRepository");
        this.bookingRepository = Contract.requireNonNull(bookingRepository, "bookingRepository");
        this.seatAllocator = Contract.requireNonNull(seatAllocator, "seatAllocator");
        this.pnrGenerator = Contract.requireNonNull(pnrGenerator, "pnrGenerator");
        this.fareCalculator = Contract.requireNonNull(fareCalculator, "fareCalculator");
    }

    /**
     * Books tickets according to the given {@link BookingRequest}.
     * <p>
     * Precondition: {@code request != null}.
     * Postcondition: on success, returns a {@link BookingConfirmation} whose booking is
     * {@code CONFIRMED}, persisted in {@link BookingRepository}, with seats marked {@code BOOKED}.
     *
     * @throws TrainNotFoundException   if the requested train number does not exist
     * @throws SeatUnavailableException if insufficient seats are available
     * @throws DuplicateBookingException if any allocated seat already belongs to an active booking
     */
    public BookingConfirmation bookTicket(BookingRequest request) {
        Contract.requireNonNull(request, "bookingRequest");

        Train train = trainRepository.findByTrainNumber(request.trainNumber())
                .orElseThrow(() -> new TrainNotFoundException(
                        "Train not found with number: " + request.trainNumber()));

        if (!train.getAvailableClasses().contains(request.travelClass())) {
            throw new SeatUnavailableException(
                    "Travel class " + request.travelClass() + " is not offered on train " + train.getTrainNumber());
        }

        AllocationResult allocationResult = seatAllocator.allocateSeats(
                train,
                request.travelClass(),
                request.seatCount(),
                request.seatPreference()
        );

        if (allocationResult instanceof AllocationResult.Failure failure) {
            throw new SeatUnavailableException(failure.reason());
        }

        AllocationResult.Success success = (AllocationResult.Success) allocationResult;
        List<Seat> reservedSeats = success.seats();

        try {
            assertNoDuplicateActiveSeatAllocation(train, request.journeyDate(), reservedSeats);

            Money totalFare = fareCalculator.calculateFare(train, request.travelClass(), reservedSeats.size());
            PNR pnr = pnrGenerator.generateUniquePnr();

            Booking booking = Booking.createPending(
                    BookingId.generate(),
                    pnr,
                    request.passenger(),
                    train,
                    request.travelClass(),
                    request.journeyDate(),
                    reservedSeats,
                    totalFare
            );

            booking.confirm();
            bookingRepository.save(booking);
            Ticket ticket = Ticket.fromConfirmedBooking(booking);

            Contract.ensure(booking.getStatus() == BookingStatus.CONFIRMED,
                    "Booking must be CONFIRMED after successful bookTicket()");
            Contract.ensure(bookingRepository.findByPnr(pnr).isPresent(),
                    "Confirmed booking must be persisted in BookingRepository");

            return new BookingConfirmation(booking, ticket, success.strategyNote());
        } catch (RuntimeException ex) {
            // Roll back reserved seats if anything fails after allocation
            seatAllocator.releaseSeats(train, reservedSeats);
            throw ex;
        }
    }

    /**
     * Cancels an existing booking by its {@link PNR} and releases all allocated seats.
     * <p>
     * Precondition: {@code pnr != null}.
     * Postcondition: booking status is {@code CANCELLED}, retains no active seats,
     * and all previously allocated seats are {@code AVAILABLE} again.
     *
     * @throws BookingNotFoundException     if no booking exists for {@code pnr}
     * @throws InvalidBookingStateException if the booking is already cancelled or failed
     */
    public Booking cancelBooking(PNR pnr) {
        Contract.requireNonNull(pnr, "pnr");

        Booking booking = bookingRepository.findByPnr(pnr)
                .orElseThrow(() -> new BookingNotFoundException("No booking found for PNR: " + pnr));

        if (booking.getStatus() == BookingStatus.CANCELLED) {
            throw new InvalidBookingStateException("Booking with PNR " + pnr + " is already CANCELLED");
        }
        if (booking.getStatus() == BookingStatus.FAILED) {
            throw new InvalidBookingStateException("Booking with PNR " + pnr + " is FAILED and cannot be cancelled");
        }

        List<Seat> seatsToRelease = booking.cancel();
        seatAllocator.releaseSeats(booking.getTrain(), seatsToRelease);
        bookingRepository.save(booking);

        Contract.ensure(booking.getStatus() == BookingStatus.CANCELLED,
                "Cancelled booking status must be CANCELLED");
        Contract.ensure(booking.getSelectedSeats().isEmpty(),
                "Cancelled booking must have no retained seats");
        return booking;
    }

    /**
     * Retrieves a booking by its unique {@link PNR}.
     */
    public Booking getBookingByPnr(PNR pnr) {
        Contract.requireNonNull(pnr, "pnr");
        return bookingRepository.findByPnr(pnr)
                .orElseThrow(() -> new BookingNotFoundException("No booking found for PNR: " + pnr));
    }

    /**
     * Returns all bookings in booking history.
     */
    public List<Booking> getBookingHistory() {
        return bookingRepository.findAll();
    }

    public SeatAllocator getSeatAllocator() {
        return seatAllocator;
    }

    private void assertNoDuplicateActiveSeatAllocation(Train train,
                                                       LocalDate journeyDate,
                                                       List<Seat> candidateSeats) {
        Set<SeatId> activeSeatIds = bookingRepository.findActiveBookings(train.getTrainId(), journeyDate).stream()
                .flatMap(b -> b.getSelectedSeats().stream())
                .map(Seat::getSeatId)
                .collect(Collectors.toSet());

        for (Seat seat : candidateSeats) {
            if (activeSeatIds.contains(seat.getSeatId())) {
                throw new DuplicateBookingException(
                        "Seat " + seat.getSeatId() + " is already assigned to an active booking on train "
                                + train.getTrainNumber() + " for " + journeyDate);
            }
        }
    }
}
