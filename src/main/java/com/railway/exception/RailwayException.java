package com.railway.exception;

/**
 * Base runtime exception for all Railway Ticket Booking domain and application errors.
 */
public class RailwayException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public RailwayException(String message) {
        super(message);
    }

    public RailwayException(String message, Throwable cause) {
        super(message, cause);
    }
}
