package com.railway.exception;

/**
 * Thrown when attempting to create a duplicate booking, duplicate PNR, or double-book a seat.
 */
public class DuplicateBookingException extends RailwayException {

    private static final long serialVersionUID = 1L;

    public DuplicateBookingException(String message) {
        super(message);
    }
}
