package com.railway.payment.idempotency;

import com.railway.payment.domain.valueobject.IdempotencyKey;

import java.time.Instant;
import java.util.Optional;

/**
 * Persistence contract for atomic idempotency key reservation and lookup.
 * Part 3 should back this with a unique database constraint on {@code idempotency_key}.
 */
public interface IdempotencyStore {

    /**
     * Outcome of attempting to atomically reserve an idempotency key.
     */
    sealed interface ReservationOutcome permits ReservationOutcome.Acquired,
            ReservationOutcome.ExistingMatch,
            ReservationOutcome.Conflict {
        record Acquired(IdempotencyRecord record) implements ReservationOutcome {
        }

        record ExistingMatch(IdempotencyRecord record) implements ReservationOutcome {
        }

        record Conflict(IdempotencyRecord existing, String incomingFingerprint) implements ReservationOutcome {
        }
    }

    ReservationOutcome reserve(IdempotencyKey key, String fingerprint, Instant now);

    void markCompleted(IdempotencyKey key, String resourceId, Instant now);

    void release(IdempotencyKey key);

    Optional<IdempotencyRecord> find(IdempotencyKey key);
}
