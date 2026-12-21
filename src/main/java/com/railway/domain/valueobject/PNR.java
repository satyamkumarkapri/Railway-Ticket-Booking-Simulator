package com.railway.domain.valueobject;

import com.railway.validation.Contract;
import com.railway.validation.Validators;

/**
 * Immutable Value Object representing a unique 10-character Passenger Name Record (PNR).
 * <p>
 * Invariant: {@code value} is strictly 10 uppercase alphanumeric characters.
 */
public record PNR(String value) {

    public PNR {
        value = Contract.requireNonBlank(value, "PNR").toUpperCase();
        Contract.require(Validators.isValidPnr(value),
                "PNR must be exactly 10 uppercase alphanumeric characters, got: " + value);
    }

    public static PNR of(String value) {
        return new PNR(value);
    }

    @Override
    public String toString() {
        return value;
    }
}
