package com.railway.domain.identifier;

import com.railway.validation.Contract;

/**
 * Strongly typed, immutable identifier for a Seat within a train.
 * <p>
 * Invariant: {@code value} is never null or blank.
 */
public record SeatId(String value) implements EntityId {

    public SeatId {
        value = Contract.requireNonBlank(value, "SeatId value").toUpperCase();
    }

    public static SeatId of(String value) {
        return new SeatId(value);
    }

    public static SeatId of(String coachNumber, int seatNumber) {
        String coach = Contract.requireNonBlank(coachNumber, "coachNumber").toUpperCase();
        Contract.require(seatNumber > 0, "seatNumber must be positive");
        return new SeatId(coach + "-" + seatNumber);
    }

    @Override
    public String toString() {
        return value;
    }
}
