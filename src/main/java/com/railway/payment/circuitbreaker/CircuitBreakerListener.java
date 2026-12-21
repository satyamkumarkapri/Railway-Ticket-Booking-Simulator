package com.railway.payment.circuitbreaker;

import java.time.Instant;

/**
 * Observer hook invoked whenever a {@link CircuitBreaker} transitions between states.
 * Part 3 monitoring/metrics adapters can subscribe here without modifying the breaker.
 */
@FunctionalInterface
public interface CircuitBreakerListener {
    void onStateTransition(String breakerName,
                           CircuitBreakerState from,
                           CircuitBreakerState to,
                           Instant at);
}
