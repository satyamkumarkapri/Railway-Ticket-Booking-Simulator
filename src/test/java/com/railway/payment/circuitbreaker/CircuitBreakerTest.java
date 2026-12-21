package com.railway.payment.circuitbreaker;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CircuitBreakerTest {

    private static final class MutableClock extends Clock {
        private Instant instant;

        MutableClock(Instant start) {
            this.instant = start;
        }

        void advance(Duration d) {
            instant = instant.plus(d);
        }

        @Override public ZoneId getZone() { return ZoneId.of("UTC"); }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return instant; }
    }

    @Test
    void coversFullStateTransitionLifecycle() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-21T10:00:00Z"));
        CircuitBreaker breaker = new CircuitBreaker("gw",
                new CircuitBreakerConfig(2, Duration.ofSeconds(10), 2), clock);

        List<String> transitions = new ArrayList<>();
        breaker.addListener((name, from, to, at) -> transitions.add(from + "->" + to));

        assertEquals(CircuitBreakerState.CLOSED, breaker.getState());
        assertTrue(breaker.allowRequest());

        // 2 consecutive failures trip CLOSED -> OPEN
        breaker.recordFailure();
        assertEquals(CircuitBreakerState.CLOSED, breaker.getState());
        breaker.recordFailure();
        assertEquals(CircuitBreakerState.OPEN, breaker.getState());

        // Requests rejected immediately while OPEN
        assertFalse(breaker.allowRequest());
        assertEquals(1L, breaker.getRejectedCount());

        // After recovery timeout -> HALF_OPEN allowing limited probes
        clock.advance(Duration.ofSeconds(10));
        assertTrue(breaker.allowRequest());
        assertEquals(CircuitBreakerState.HALF_OPEN, breaker.getState());
        assertTrue(breaker.allowRequest());
        assertFalse(breaker.allowRequest()); // 3rd probe rejected!

        // Probe failure re-opens circuit: HALF_OPEN -> OPEN
        breaker.recordFailure();
        assertEquals(CircuitBreakerState.OPEN, breaker.getState());

        // Recover again and succeed 2 probes: HALF_OPEN -> CLOSED
        clock.advance(Duration.ofSeconds(10));
        assertTrue(breaker.allowRequest());
        assertTrue(breaker.allowRequest());
        breaker.recordSuccess();
        breaker.recordSuccess();
        assertEquals(CircuitBreakerState.CLOSED, breaker.getState());

        assertEquals(List.of(
                "CLOSED->OPEN",
                "OPEN->HALF_OPEN",
                "HALF_OPEN->OPEN",
                "OPEN->HALF_OPEN",
                "HALF_OPEN->CLOSED"
        ), transitions);
    }
}
