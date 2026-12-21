package com.railway.exception;

/**
 * Thrown when a monetary operation violates currency compatibility, overflow, or sign rules.
 */
public class InvalidMoneyOperationException extends RailwayException {

    private static final long serialVersionUID = 1L;

    public InvalidMoneyOperationException(String message) {
        super(message);
    }

    public InvalidMoneyOperationException(String message, Throwable cause) {
        super(message, cause);
    }
}
