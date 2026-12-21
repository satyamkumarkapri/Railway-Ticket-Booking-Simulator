package com.railway.payment.domain.valueobject;

import com.railway.validation.Contract;

import java.util.UUID;

/**
 * Unique client-supplied key identifying a logical payment or refund request
 * for idempotency guarantees.
 */
public record IdempotencyKey(String value) {

    public IdempotencyKey {
        value = Contract.requireNonBlank(value, "IdempotencyKey value");
        Contract.require(value.length() <= 128, "IdempotencyKey must be at most 128 characters");
    }

    public static IdempotencyKey of(String value) {
        return new IdempotencyKey(value);
    }

    public static IdempotencyKey generate() {
        return new IdempotencyKey("IDEMP-" + UUID.randomUUID());
    }

    @Override
    public String toString() {
        return value;
    }
}
