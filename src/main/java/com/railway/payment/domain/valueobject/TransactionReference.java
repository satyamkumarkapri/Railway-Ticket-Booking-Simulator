package com.railway.payment.domain.valueobject;

import com.railway.validation.Contract;

import java.util.UUID;

/**
 * Immutable external/gateway transaction reference number.
 */
public record TransactionReference(String value) {

    public TransactionReference {
        value = Contract.requireNonBlank(value, "TransactionReference value");
    }

    public static TransactionReference of(String value) {
        return new TransactionReference(value);
    }

    public static TransactionReference generate(String prefix) {
        String safePrefix = (prefix == null || prefix.isBlank()) ? "TXN" : prefix.trim().toUpperCase();
        return new TransactionReference(safePrefix + "-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase());
    }

    @Override
    public String toString() {
        return value;
    }
}
