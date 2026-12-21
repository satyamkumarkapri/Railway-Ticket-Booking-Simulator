package com.railway.payment.payment.gateway;

import com.railway.payment.domain.valueobject.IdempotencyKey;
import com.railway.payment.domain.valueobject.TransactionReference;

/**
 * Stable external payment gateway contract.
 * Part 2 ships {@link SimulatedPaymentGateway}; production integrations plug in real PSP adapters here.
 */
public interface PaymentGateway {

    GatewayChargeResponse charge(GatewayChargeRequest request);

    GatewayChargeResponse verifyTransaction(IdempotencyKey idempotencyKey, TransactionReference reference);

    GatewayRefundResponse refund(GatewayRefundRequest request);
}
