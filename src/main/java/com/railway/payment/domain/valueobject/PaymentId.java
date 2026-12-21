package com.railway.payment.domain.valueobject;

import com.railway.validation.Contract;

import java.util.UUID;

/**
 * Strongly typed immutable identifier for a {@code Payment}.
 */
public record PaymentId(String value) {

    public PaymentId {
        value = Contract.requireNonBlank(value, "PaymentId value");
    }

    public static PaymentId of(String value) {
        return new PaymentId(value);
    }

    public static PaymentId generate() {
        return new PaymentId("PAY-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
    }

    @Override
    public String toString() {
        return value;
    }
}
