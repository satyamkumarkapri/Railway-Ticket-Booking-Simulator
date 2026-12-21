package com.railway.payment.circuitbreaker;

/**
 * States of the {@link CircuitBreaker} state machine.
 */
public enum CircuitBreakerState {
    CLOSED,
    OPEN,
    HALF_OPEN
}
