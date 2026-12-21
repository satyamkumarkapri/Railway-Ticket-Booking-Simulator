package com.railway.domain.valueobject;

import com.railway.exception.PassengerValidationException;
import com.railway.validation.Validators;

/**
 * Immutable Value Object representing a validated 10-digit Indian mobile contact number.
 * <p>
 * Invariant: {@code value} is normalized to exactly 10 digits starting with 6-9.
 */
public record ContactNumber(String value) {

    public ContactNumber {
        if (rawIsInvalid(value)) {
            throw new PassengerValidationException(
                    "Invalid contact number: must be a valid 10-digit Indian mobile number (optional +91 prefix)");
        }
        value = Validators.normalizeContactNumber(value);
    }

    private static boolean rawIsInvalid(String raw) {
        return !Validators.isValidContactNumber(raw);
    }

    public static ContactNumber of(String raw) {
        return new ContactNumber(raw);
    }

    public String formatted() {
        return "+91-" + value;
    }

    @Override
    public String toString() {
        return formatted();
    }
}
