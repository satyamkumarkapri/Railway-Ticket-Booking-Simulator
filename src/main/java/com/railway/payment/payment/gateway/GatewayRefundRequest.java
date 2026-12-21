package com.railway.payment.payment.gateway;

import com.railway.domain.valueobject.Money;
import com.railway.payment.domain.valueobject.IdempotencyKey;
import com.railway.payment.domain.valueobject.PaymentId;
import com.railway.payment.domain.valueobject.RefundId;
import com.railway.payment.domain.valueobject.TransactionReference;

/**
 * Gateway refund request payload.
 */
public record GatewayRefundRequest(
        RefundId refundId,
        PaymentId paymentId,
        TransactionReference originalTransactionReference,
        Money netRefundAmount,
        IdempotencyKey idempotencyKey,
        String reason
) {
}
