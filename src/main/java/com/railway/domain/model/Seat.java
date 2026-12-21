package com.railway.domain.model;

import com.railway.domain.enums.SeatStatus;
import com.railway.domain.enums.SeatType;
import com.railway.domain.enums.TravelClass;
import com.railway.domain.identifier.SeatId;
import com.railway.validation.Contract;

import java.util.Objects;

/**
 * Domain Entity representing an individual physical seat in a train coach.
 * <p>
 * <b>Object Invariants:</b>
 * <ul>
 *     <li>{@code seatId} is never null.</li>
 *     <li>{@code coachNumber} is never null or blank (normalized uppercase).</li>
 *     <li>{@code seatNumber} is strictly positive.</li>
 *     <li>{@code travelClass}, {@code seatType}, and {@code status} are never null.</li>
 *     <li>Lifecycle transitions follow {@code AVAILABLE -> RESERVED -> BOOKED} and back to {@code AVAILABLE} on release.</li>
 * </ul>
 * Entity equality is based strictly on {@link SeatId}.
 */
public class Seat {

    private final SeatId seatId;
    private final String coachNumber;
    private final int seatNumber;
    private final TravelClass travelClass;
    private final SeatType seatType;
    private SeatStatus status;

    public Seat(SeatId seatId,
                String coachNumber,
                int seatNumber,
                TravelClass travelClass,
                SeatType seatType) {
        this.seatId = Contract.requireNonNull(seatId, "seatId");
        this.coachNumber = Contract.requireNonBlank(coachNumber, "coachNumber").toUpperCase();
        Contract.require(seatNumber > 0, "seatNumber must be positive");
        this.seatNumber = seatNumber;
        this.travelClass = Contract.requireNonNull(travelClass, "travelClass");
        this.seatType = Contract.requireNonNull(seatType, "seatType");
        this.status = SeatStatus.AVAILABLE;
        checkInvariants();
    }

    public boolean isAvailable() {
        return status == SeatStatus.AVAILABLE;
    }

    /**
     * Reserves an available seat during booking allocation.
     * Precondition: seat must currently be {@link SeatStatus#AVAILABLE}.
     * Postcondition: seat status becomes {@link SeatStatus#RESERVED}.
     */
    public void reserve() {
        Contract.requireState(status == SeatStatus.AVAILABLE,
                "Seat " + seatId + " cannot be reserved because current status is " + status);
        this.status = SeatStatus.RESERVED;
        Contract.ensure(status == SeatStatus.RESERVED, "Seat status must be RESERVED after reserve()");
    }

    /**
     * Marks a reserved seat as booked when its booking is confirmed.
     * Precondition: seat must currently be {@link SeatStatus#RESERVED}.
     * Postcondition: seat status becomes {@link SeatStatus#BOOKED}.
     */
    public void markBooked() {
        Contract.requireState(status == SeatStatus.RESERVED,
                "Seat " + seatId + " cannot be marked BOOKED because current status is " + status);
        this.status = SeatStatus.BOOKED;
        Contract.ensure(status == SeatStatus.BOOKED, "Seat status must be BOOKED after markBooked()");
    }

    /**
     * Releases a reserved or booked seat back to {@link SeatStatus#AVAILABLE}.
     * Precondition: seat must not already be {@link SeatStatus#AVAILABLE}.
     * Postcondition: seat status becomes {@link SeatStatus#AVAILABLE}.
     */
    public void release() {
        Contract.requireState(status != SeatStatus.AVAILABLE,
                "Seat " + seatId + " is already AVAILABLE and cannot be released again");
        this.status = SeatStatus.AVAILABLE;
        Contract.ensure(status == SeatStatus.AVAILABLE, "Seat status must be AVAILABLE after release()");
    }

    private void checkInvariants() {
        Contract.checkInvariant(seatId != null, "SeatId must not be null");
        Contract.checkInvariant(coachNumber != null && !coachNumber.isBlank(), "coachNumber must not be blank");
        Contract.checkInvariant(seatNumber > 0, "seatNumber must be positive");
        Contract.checkInvariant(travelClass != null, "travelClass must not be null");
        Contract.checkInvariant(seatType != null, "seatType must not be null");
        Contract.checkInvariant(status != null, "status must not be null");
    }

    public SeatId getSeatId() {
        return seatId;
    }

    public String getCoachNumber() {
        return coachNumber;
    }

    public int getSeatNumber() {
        return seatNumber;
    }

    public TravelClass getTravelClass() {
        return travelClass;
    }

    public SeatType getSeatType() {
        return seatType;
    }

    public SeatStatus getStatus() {
        return status;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Seat seat)) {
            return false;
        }
        return seatId.equals(seat.seatId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(seatId);
    }

    @Override
    public String toString() {
        return seatId + " [" + travelClass.getCode() + ", " + seatType.getShortCode() + ", " + status + "]";
    }
}
