package com.railway.exception;

/**
 * Thrown when passenger data violates domain validation rules or invariants.
 */
public class PassengerValidationException extends RailwayException {

    private static final long serialVersionUID = 1L;

    public PassengerValidationException(String message) {
        super(message);
    }
}
