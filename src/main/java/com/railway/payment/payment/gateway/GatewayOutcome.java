package com.railway.payment.payment.gateway;

/**
 * Outcome types returned by {@link PaymentGateway} charge, verify, and refund calls.
 */
public enum GatewayOutcome {
    SUCCESS,
    FAILED_INSUFFICIENT_BALANCE,
    FAILED_INVALID_DETAILS,
    FAILED_REJECTED,
    TIMEOUT,
    UNAVAILABLE,
    DUPLICATE_REQUEST
}
