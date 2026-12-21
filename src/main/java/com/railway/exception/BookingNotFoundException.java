package com.railway.exception;

/**
 * Thrown when a booking cannot be found by ID or PNR.
 */
public class BookingNotFoundException extends RailwayException {

    private static final long serialVersionUID = 1L;

    public BookingNotFoundException(String message) {
        super(message);
    }
}
