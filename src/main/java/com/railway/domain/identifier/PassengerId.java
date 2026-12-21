package com.railway.domain.identifier;

import com.railway.validation.Contract;

import java.util.UUID;

/**
 * Strongly typed, immutable identifier for a Passenger.
 * <p>
 * Invariant: {@code value} is never null or blank.
 */
public record PassengerId(String value) implements EntityId {

    public PassengerId {
        value = Contract.requireNonBlank(value, "PassengerId value");
    }

    public static PassengerId of(String value) {
        return new PassengerId(value);
    }

    public static PassengerId generate() {
        return new PassengerId("PAS-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
    }

    @Override
    public String toString() {
        return value;
    }
}
