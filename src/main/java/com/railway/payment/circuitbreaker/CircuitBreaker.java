package com.railway.payment.circuitbreaker;

import com.railway.validation.Contract;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Thread-safe three-state Circuit Breaker ({@code CLOSED -> OPEN -> HALF_OPEN -> CLOSED})
 * protecting downstream payment gateways from repeated calls during outages.
 * <p>
 * Note: Only infrastructure failures should call {@link #recordFailure()}. Expected business
 * rejections (e.g., insufficient balance, invalid card) MUST NOT trip the circuit breaker.
 */
public class CircuitBreaker {

    private static final Logger log = LoggerFactory.getLogger(CircuitBreaker.class);

    private final String name;
    private final CircuitBreakerConfig config;
    private final Clock clock;
    private final List<CircuitBreakerListener> listeners = new CopyOnWriteArrayList<>();

    private CircuitBreakerState state = CircuitBreakerState.CLOSED;
    private int consecutiveFailures = 0;
    private int halfOpenInFlight = 0;
    private int halfOpenSuccesses = 0;
    private Instant openedAt;
    private long rejectedCount = 0L;

    public CircuitBreaker(String name, CircuitBreakerConfig config) {
        this(name, config, Clock.systemUTC());
    }

    public CircuitBreaker(String name, CircuitBreakerConfig config, Clock clock) {
        this.name = Contract.requireNonBlank(name, "circuitBreaker name");
        this.config = Contract.requireNonNull(config, "circuitBreaker config");
        this.clock = Contract.requireNonNull(clock, "clock");
    }

    public void addListener(CircuitBreakerListener listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    /**
     * Checks whether a single request may proceed through the breaker.
     */
    public synchronized boolean allowRequest() {
        Instant now = clock.instant();
        return switch (state) {
            case CLOSED -> true;
            case OPEN -> {
                if (!now.isBefore(openedAt.plus(config.recoveryTimeout()))) {
                    transitionTo(CircuitBreakerState.HALF_OPEN, now);
                    halfOpenInFlight = 1;
                    halfOpenSuccesses = 0;
                    yield true;
                }
                rejectedCount++;
                log.debug("CircuitBreaker '{}' rejected request (OPEN)", name);
                yield false;
            }
            case HALF_OPEN -> {
                if (halfOpenInFlight < config.halfOpenMaxCalls()) {
                    halfOpenInFlight++;
                    yield true;
                }
                rejectedCount++;
                log.debug("CircuitBreaker '{}' rejected excess probe request (HALF_OPEN)", name);
                yield false;
            }
        };
    }

    /**
     * Records a healthy dependency response.
     */
    public synchronized void recordSuccess() {
        Instant now = clock.instant();
        switch (state) {
            case CLOSED -> consecutiveFailures = 0;
            case HALF_OPEN -> {
                halfOpenSuccesses++;
                if (halfOpenSuccesses >= config.halfOpenMaxCalls()) {
                    consecutiveFailures = 0;
                    halfOpenInFlight = 0;
                    halfOpenSuccesses = 0;
                    openedAt = null;
                    transitionTo(CircuitBreakerState.CLOSED, now);
                }
            }
            case OPEN -> {
                // Late response from a request started before opening; ignore.
            }
        }
    }

    /**
     * Records a transient infrastructure failure.
     */
    public synchronized void recordFailure() {
        Instant now = clock.instant();
        switch (state) {
            case CLOSED -> {
                consecutiveFailures++;
                if (consecutiveFailures >= config.failureThreshold()) {
                    openedAt = now;
                    transitionTo(CircuitBreakerState.OPEN, now);
                }
            }
            case HALF_OPEN -> {
                halfOpenInFlight = 0;
                halfOpenSuccesses = 0;
                openedAt = now;
                transitionTo(CircuitBreakerState.OPEN, now);
            }
            case OPEN -> openedAt = now;
        }
    }

    /**
     * Resets the circuit breaker back to {@code CLOSED} (useful for administrative reset or tests).
     */
    public synchronized void reset() {
        Instant now = clock.instant();
        consecutiveFailures = 0;
        halfOpenInFlight = 0;
        halfOpenSuccesses = 0;
        openedAt = null;
        if (state != CircuitBreakerState.CLOSED) {
            transitionTo(CircuitBreakerState.CLOSED, now);
        }
    }

    private void transitionTo(CircuitBreakerState target, Instant now) {
        CircuitBreakerState previous = this.state;
        this.state = target;
        log.warn("CircuitBreaker '{}' transitioned: {} -> {} at {}", name, previous, target, now);
        for (CircuitBreakerListener listener : listeners) {
            listener.onStateTransition(name, previous, target, now);
        }
    }

    public synchronized CircuitBreakerState getState() {
        return state;
    }

    public synchronized int getConsecutiveFailures() {
        return consecutiveFailures;
    }

    public synchronized long getRejectedCount() {
        return rejectedCount;
    }

    public String getName() {
        return name;
    }

    public CircuitBreakerConfig getConfig() {
        return config;
    }
}
