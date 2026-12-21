package com.railway.validation;

import com.railway.exception.InvalidBookingStateException;

/**
 * Utility class enforcing Design by Contract (DbC) checks at runtime:
 * preconditions, postconditions, state guards, and class invariants.
 */
public final class Contract {

    private Contract() {
        // Utility class
    }

    /**
     * Enforces a method precondition.
     *
     * @param condition condition that must be true
     * @param message   descriptive failure message
     * @throws IllegalArgumentException if condition is false
     */
    public static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException("Precondition violated: " + message);
        }
    }

    /**
     * Enforces a non-null precondition.
     *
     * @param value reference to check
     * @param name  parameter or field name
     * @param <T>   type of the reference
     * @return the non-null reference
     * @throws IllegalArgumentException if value is null
     */
    public static <T> T requireNonNull(T value, String name) {
        if (value == null) {
            throw new IllegalArgumentException("Precondition violated: " + name + " must not be null");
        }
        return value;
    }

    /**
     * Enforces a non-blank string precondition.
     *
     * @param value string to check
     * @param name  parameter or field name
     * @return trimmed string
     * @throws IllegalArgumentException if value is null or blank
     */
    public static String requireNonBlank(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Precondition violated: " + name + " must not be blank");
        }
        return value.trim();
    }

    /**
     * Enforces a state precondition for stateful transitions.
     *
     * @param condition condition that must hold for the current object state
     * @param message   descriptive failure message
     * @throws InvalidBookingStateException if condition is false
     */
    public static void requireState(boolean condition, String message) {
        if (!condition) {
            throw new InvalidBookingStateException("State precondition violated: " + message);
        }
    }

    /**
     * Enforces a method postcondition.
     *
     * @param condition condition that must hold after the method completes
     * @param message   descriptive failure message
     * @throws IllegalStateException if condition is false
     */
    public static void ensure(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException("Postcondition violated: " + message);
        }
    }

    /**
     * Enforces a class invariant.
     *
     * @param condition invariant that must always hold for a valid object
     * @param message   descriptive failure message
     * @throws IllegalStateException if condition is false
     */
    public static void checkInvariant(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException("Invariant violated: " + message);
        }
    }
}
