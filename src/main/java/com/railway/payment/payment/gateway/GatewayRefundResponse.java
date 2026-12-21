package com.railway.payment.payment.gateway;

import com.railway.payment.domain.valueobject.TransactionReference;

import java.time.Instant;

/**
 * Response from a payment gateway refund call.
 */
public record GatewayRefundResponse(
        GatewayOutcome outcome,
        TransactionReference refundReference,
        String message,
        Instant timestamp
) {
    public boolean isSuccess() {
        return outcome == GatewayOutcome.SUCCESS || outcome == GatewayOutcome.DUPLICATE_REQUEST;
    }
}
