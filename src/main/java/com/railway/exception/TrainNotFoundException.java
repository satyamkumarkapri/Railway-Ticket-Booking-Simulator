package com.railway.exception;

/**
 * Thrown when a requested train cannot be found by ID or train number.
 */
public class TrainNotFoundException extends RailwayException {

    private static final long serialVersionUID = 1L;

    public TrainNotFoundException(String message) {
        super(message);
    }
}
