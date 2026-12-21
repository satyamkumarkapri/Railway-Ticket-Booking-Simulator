package com.railway.payment.idempotency;

import com.railway.payment.domain.valueobject.IdempotencyKey;
import com.railway.validation.Contract;

import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Thread-safe in-memory {@link IdempotencyStore} guaranteeing atomic reservation
 * under concurrent duplicate requests via {@link ConcurrentHashMap#compute}.
 */
public class InMemoryIdempotencyStore implements IdempotencyStore {

    private final ConcurrentHashMap<String, IdempotencyRecord> records = new ConcurrentHashMap<>();

    @Override
    public ReservationOutcome reserve(IdempotencyKey key, String fingerprint, Instant now) {
        Contract.requireNonNull(key, "key");
        Contract.requireNonBlank(fingerprint, "fingerprint");
        Contract.requireNonNull(now, "now");

        AtomicReference<ReservationOutcome> outcome = new AtomicReference<>();

        records.compute(key.value(), (k, existing) -> {
            if (existing == null) {
                IdempotencyRecord created = new IdempotencyRecord(
                        key, fingerprint, IdempotencyRecord.Status.IN_PROGRESS, null, now, now);
                outcome.set(new ReservationOutcome.Acquired(created));
                return created;
            }
            if (!existing.fingerprint().equals(fingerprint)) {
                outcome.set(new ReservationOutcome.Conflict(existing, fingerprint));
                return existing;
            }
            outcome.set(new ReservationOutcome.ExistingMatch(existing));
            return existing;
        });

        return outcome.get();
    }

    @Override
    public void markCompleted(IdempotencyKey key, String resourceId, Instant now) {
        Contract.requireNonNull(key, "key");
        records.computeIfPresent(key.value(), (k, existing) -> existing.complete(resourceId, now));
    }

    @Override
    public void release(IdempotencyKey key) {
        if (key != null) {
            records.remove(key.value());
        }
    }

    @Override
    public Optional<IdempotencyRecord> find(IdempotencyKey key) {
        if (key == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(records.get(key.value()));
    }
}
