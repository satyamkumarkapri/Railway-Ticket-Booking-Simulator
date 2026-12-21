package com.railway.domain.identifier;

import com.railway.validation.Contract;

import java.util.UUID;

/**
 * Strongly typed, immutable identifier for a Booking.
 * <p>
 * Invariant: {@code value} is never null or blank.
 */
public record BookingId(String value) implements EntityId {

    public BookingId {
        value = Contract.requireNonBlank(value, "BookingId value");
    }

    public static BookingId of(String value) {
        return new BookingId(value);
    }

    public static BookingId generate() {
        return new BookingId("BKG-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
    }

    @Override
    public String toString() {
        return value;
    }
}
