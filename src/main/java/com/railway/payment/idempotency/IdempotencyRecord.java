package com.railway.payment.idempotency;

import com.railway.payment.domain.valueobject.IdempotencyKey;
import com.railway.validation.Contract;

import java.time.Instant;

/**
 * Stored record tracking an idempotent request's fingerprint, lifecycle, and final result ID.
 */
public record IdempotencyRecord(
        IdempotencyKey key,
        String fingerprint,
        Status status,
        String resourceId,
        Instant createdAt,
        Instant updatedAt
) {
    public enum Status {
        IN_PROGRESS,
        COMPLETED
    }

    public IdempotencyRecord {
        Contract.requireNonNull(key, "key");
        fingerprint = Contract.requireNonBlank(fingerprint, "fingerprint");
        Contract.requireNonNull(status, "status");
        Contract.requireNonNull(createdAt, "createdAt");
        Contract.requireNonNull(updatedAt, "updatedAt");
    }

    public IdempotencyRecord complete(String resolvedResourceId, Instant now) {
        return new IdempotencyRecord(
                key,
                fingerprint,
                Status.COMPLETED,
                Contract.requireNonBlank(resolvedResourceId, "resolvedResourceId"),
                createdAt,
                Contract.requireNonNull(now, "updatedAt")
        );
    }
}
