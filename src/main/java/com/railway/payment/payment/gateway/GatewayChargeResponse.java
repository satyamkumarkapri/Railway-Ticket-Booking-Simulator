package com.railway.payment.payment.gateway;

import com.railway.payment.domain.valueobject.TransactionReference;

import java.time.Instant;

/**
 * Response from a payment gateway charge or verification call.
 */
public record GatewayChargeResponse(
        GatewayOutcome outcome,
        TransactionReference transactionReference,
        String message,
        Instant timestamp
) {
    public boolean isSuccess() {
        return outcome == GatewayOutcome.SUCCESS || outcome == GatewayOutcome.DUPLICATE_REQUEST;
    }
}
