package com.railway.domain.model;

import com.railway.domain.enums.BookingStatus;
import com.railway.domain.enums.TravelClass;
import com.railway.domain.identifier.BookingId;
import com.railway.domain.valueobject.Money;
import com.railway.domain.valueobject.PNR;
import com.railway.validation.Contract;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Aggregate Root representing a railway ticket booking and its lifecycle.
 * <p>
 * <b>Object Invariants:</b>
 * <ul>
 *     <li>{@code bookingId}, {@code pnr}, {@code passenger}, {@code train}, {@code travelClass},
 *         {@code bookingDate}, {@code journeyDate}, {@code totalFare}, and {@code status} are never null.</li>
 *     <li>{@code totalFare} is never negative.</li>
 *     <li>{@code CONFIRMED} bookings must always have at least one allocated seat.</li>
 *     <li>{@code CANCELLED} and {@code FAILED} bookings must never retain active seat allocations.</li>
 *     <li>{@code pnr} uniqueness is enforced by {@code BookingRepository}.</li>
 *     <li>No two active bookings may hold the same seat for the same train and journey date.</li>
 * </ul>
 * Note: Pricing and payment processing intentionally live outside this class so Part 2 can plug them in cleanly.
 */
public class Booking {

    private final BookingId bookingId;
    private final PNR pnr;
    private final Passenger passenger;
    private final Train train;
    private final TravelClass travelClass;
    private final LocalDate journeyDate;
    private final LocalDateTime bookingDate;
    private final List<Seat> selectedSeats;
    private Money totalFare;
    private BookingStatus status;
    private LocalDateTime cancelledAt;
    private String failureReason;

    private Booking(BookingId bookingId,
                    PNR pnr,
                    Passenger passenger,
                    Train train,
                    TravelClass travelClass,
                    LocalDate journeyDate,
                    LocalDateTime bookingDate,
                    List<Seat> initialSeats,
                    Money totalFare) {
        this.bookingId = Contract.requireNonNull(bookingId, "bookingId");
        this.pnr = Contract.requireNonNull(pnr, "pnr");
        this.passenger = Contract.requireNonNull(passenger, "passenger");
        this.train = Contract.requireNonNull(train, "train");
        this.travelClass = Contract.requireNonNull(travelClass, "travelClass");
        this.journeyDate = Contract.requireNonNull(journeyDate, "journeyDate");
        this.bookingDate = Contract.requireNonNull(bookingDate, "bookingDate");
        this.selectedSeats = new ArrayList<>();
        if (initialSeats != null) {
            this.selectedSeats.addAll(initialSeats);
        }
        this.totalFare = Contract.requireNonNull(totalFare, "totalFare").requireNonNegative("Total fare");
        this.status = BookingStatus.PENDING;
        checkInvariants();
    }

    /**
     * Creates a new booking in the {@link BookingStatus#PENDING} state.
     */
    public static Booking createPending(BookingId bookingId,
                                        PNR pnr,
                                        Passenger passenger,
                                        Train train,
                                        TravelClass travelClass,
                                        LocalDate journeyDate,
                                        List<Seat> reservedSeats,
                                        Money totalFare) {
        return new Booking(
                bookingId,
                pnr,
                passenger,
                train,
                travelClass,
                journeyDate,
                LocalDateTime.now(),
                reservedSeats,
                totalFare
        );
    }

    /**
     * Rehydrates a persisted {@link Booking} aggregate from durable storage without changing lifecycle invariants.
     */
    public static Booking rehydrate(BookingId bookingId,
                                    PNR pnr,
                                    Passenger passenger,
                                    Train train,
                                    TravelClass travelClass,
                                    LocalDate journeyDate,
                                    LocalDateTime bookingDate,
                                    List<Seat> allocatedSeats,
                                    Money totalFare,
                                    BookingStatus status,
                                    LocalDateTime cancelledAt,
                                    String failureReason) {
        Booking booking = new Booking(
                bookingId,
                pnr,
                passenger,
                train,
                travelClass,
                journeyDate,
                bookingDate,
                allocatedSeats,
                totalFare
        );
        booking.status = Contract.requireNonNull(status, "status");
        booking.cancelledAt = cancelledAt;
        booking.failureReason = failureReason;
        booking.checkInvariants();
        return booking;
    }

    /**
     * Confirms this pending booking and marks its reserved seats as {@code BOOKED}.
     * <p>
     * Preconditions: status is {@code PENDING} and at least one seat is attached.
     * Postcondition: status is {@code CONFIRMED} and {@code selectedSeats} is non-empty.
     */
    public void confirm() {
        Contract.requireState(status.canTransitionTo(BookingStatus.CONFIRMED),
                "Cannot confirm booking " + pnr + " from state " + status);
        Contract.requireState(!selectedSeats.isEmpty(),
                "Cannot confirm booking " + pnr + " without at least one allocated seat");

        for (Seat seat : selectedSeats) {
            seat.markBooked();
        }
        this.status = BookingStatus.CONFIRMED;
        checkInvariants();
        Contract.ensure(status == BookingStatus.CONFIRMED, "Booking status must be CONFIRMED");
    }

    /**
     * Cancels this booking and clears active seat allocations.
     * Caller (typically {@code BookingService}) should also release seats via {@code SeatAllocator}.
     * <p>
     * Precondition: booking must be {@code PENDING} or {@code CONFIRMED} (not already cancelled/failed).
     * Postcondition: status is {@code CANCELLED} and active {@code selectedSeats} list is empty.
     */
    public List<Seat> cancel() {
        Contract.requireState(status.canTransitionTo(BookingStatus.CANCELLED),
                "Booking " + pnr + " cannot be cancelled from current state: " + status);

        List<Seat> releasedSeats = List.copyOf(selectedSeats);
        this.selectedSeats.clear();
        this.status = BookingStatus.CANCELLED;
        this.cancelledAt = LocalDateTime.now();
        checkInvariants();
        Contract.ensure(status == BookingStatus.CANCELLED && selectedSeats.isEmpty(),
                "Cancelled booking must retain no active seats");
        return releasedSeats;
    }

    /**
     * Marks a pending booking as failed and clears any attached seats.
     */
    public List<Seat> markFailed(String reason) {
        Contract.requireState(status.canTransitionTo(BookingStatus.FAILED),
                "Booking " + pnr + " cannot transition to FAILED from state: " + status);
        this.failureReason = (reason == null || reason.isBlank()) ? "Unknown failure" : reason.trim();
        List<Seat> releasedSeats = List.copyOf(selectedSeats);
        this.selectedSeats.clear();
        this.status = BookingStatus.FAILED;
        checkInvariants();
        return releasedSeats;
    }

    /**
     * Allows Part 2 pricing modules to apply an updated non-negative fare while the booking is still PENDING.
     */
    public void updateFare(Money newFare) {
        Contract.requireState(status == BookingStatus.PENDING,
                "Fare can only be updated while booking is PENDING");
        this.totalFare = Contract.requireNonNull(newFare, "newFare").requireNonNegative("Updated fare");
        checkInvariants();
    }

    private void checkInvariants() {
        Contract.checkInvariant(bookingId != null, "bookingId must not be null");
        Contract.checkInvariant(pnr != null, "pnr must not be null");
        Contract.checkInvariant(passenger != null, "passenger must not be null");
        Contract.checkInvariant(train != null, "train must not be null");
        Contract.checkInvariant(travelClass != null, "travelClass must not be null");
        Contract.checkInvariant(journeyDate != null, "journeyDate must not be null");
        Contract.checkInvariant(bookingDate != null, "bookingDate must not be null");
        Contract.checkInvariant(totalFare != null && !totalFare.isNegative(), "totalFare must not be negative");
        Contract.checkInvariant(status != null, "status must not be null");

        if (status == BookingStatus.CONFIRMED) {
            Contract.checkInvariant(!selectedSeats.isEmpty(),
                    "CONFIRMED booking must have at least one allocated seat");
        }
        if (status == BookingStatus.CANCELLED || status == BookingStatus.FAILED) {
            Contract.checkInvariant(selectedSeats.isEmpty(),
                    status + " booking must not retain active seat allocations");
        }
    }

    public BookingId getBookingId() {
        return bookingId;
    }

    public PNR getPnr() {
        return pnr;
    }

    public Passenger getPassenger() {
        return passenger;
    }

    public Train getTrain() {
        return train;
    }

    public TravelClass getTravelClass() {
        return travelClass;
    }

    public LocalDate getJourneyDate() {
        return journeyDate;
    }

    public LocalDateTime getBookingDate() {
        return bookingDate;
    }

    /**
     * Returns an unmodifiable defensive copy of the currently allocated seats.
     */
    public List<Seat> getSelectedSeats() {
        return Collections.unmodifiableList(new ArrayList<>(selectedSeats));
    }

    public Money getTotalFare() {
        return totalFare;
    }

    public BookingStatus getStatus() {
        return status;
    }

    public LocalDateTime getCancelledAt() {
        return cancelledAt;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public boolean isActive() {
        return status.isActive();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Booking booking)) {
            return false;
        }
        return bookingId.equals(booking.bookingId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(bookingId);
    }

    @Override
    public String toString() {
        return "Booking{" + pnr + ", train=" + train.getTrainNumber()
                + ", status=" + status + ", fare=" + totalFare + "}";
    }
}
