package com.railway.payment.domain.enums;

/**
 * Supported payment instruments in the Railway Payment module.
 * Raw card numbers, CVVs, banking passwords, and UPI PINs are never collected or stored.
 */
public enum PaymentMethod {
    UPI("UPI"),
    CREDIT_CARD("Credit Card"),
    DEBIT_CARD("Debit Card"),
    NET_BANKING("Net Banking"),
    WALLET("Digital Wallet");

    private final String displayName;

    PaymentMethod(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    @Override
    public String toString() {
        return displayName;
    }
}
