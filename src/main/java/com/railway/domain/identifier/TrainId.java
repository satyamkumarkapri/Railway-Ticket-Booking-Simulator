package com.railway.domain.identifier;

import com.railway.validation.Contract;

import java.util.UUID;

/**
 * Strongly typed, immutable identifier for a Train.
 * <p>
 * Invariant: {@code value} is never null or blank.
 */
public record TrainId(String value) implements EntityId {

    public TrainId {
        value = Contract.requireNonBlank(value, "TrainId value");
    }

    public static TrainId of(String value) {
        return new TrainId(value);
    }

    public static TrainId generate() {
        return new TrainId("TRN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
    }

    @Override
    public String toString() {
        return value;
    }
}
