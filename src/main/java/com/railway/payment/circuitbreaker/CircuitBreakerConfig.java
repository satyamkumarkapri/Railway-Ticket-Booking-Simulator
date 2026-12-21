package com.railway.payment.circuitbreaker;

import com.railway.validation.Contract;

import java.time.Duration;

/**
 * Configuration record governing {@link CircuitBreaker} thresholds and recovery windows.
 */
public record CircuitBreakerConfig(
        int failureThreshold,
        Duration recoveryTimeout,
        int halfOpenMaxCalls
) {
    public CircuitBreakerConfig {
        Contract.require(failureThreshold >= 1, "failureThreshold must be >= 1");
        Contract.requireNonNull(recoveryTimeout, "recoveryTimeout");
        Contract.require(!recoveryTimeout.isNegative(), "recoveryTimeout cannot be negative");
        Contract.require(halfOpenMaxCalls >= 1, "halfOpenMaxCalls must be >= 1");
    }

    public static CircuitBreakerConfig defaults() {
        return new CircuitBreakerConfig(3, Duration.ofSeconds(10), 2);
    }
}
