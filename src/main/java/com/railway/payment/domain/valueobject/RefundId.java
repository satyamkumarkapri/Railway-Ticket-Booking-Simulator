package com.railway.payment.domain.valueobject;

import com.railway.validation.Contract;

import java.util.UUID;

/**
 * Strongly typed immutable identifier for a {@code Refund}.
 */
public record RefundId(String value) {

    public RefundId {
        value = Contract.requireNonBlank(value, "RefundId value");
    }

    public static RefundId of(String value) {
        return new RefundId(value);
    }

    public static RefundId generate() {
        return new RefundId("RFD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
    }

    @Override
    public String toString() {
        return value;
    }
}
