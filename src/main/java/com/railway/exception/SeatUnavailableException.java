package com.railway.exception;

/**
 * Thrown when requested seats are not available for allocation.
 */
public class SeatUnavailableException extends RailwayException {

    private static final long serialVersionUID = 1L;

    public SeatUnavailableException(String message) {
        super(message);
    }
}
