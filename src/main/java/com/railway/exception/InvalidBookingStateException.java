package com.railway.exception;

/**
 * Thrown when a booking lifecycle transition or state operation is invalid.
 */
public class InvalidBookingStateException extends RailwayException {

    private static final long serialVersionUID = 1L;

    public InvalidBookingStateException(String message) {
        super(message);
    }
}
