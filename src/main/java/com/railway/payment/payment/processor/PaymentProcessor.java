package com.railway.payment.payment.processor;

import com.railway.payment.domain.enums.PaymentMethod;
import com.railway.payment.domain.model.Payment;
import com.railway.payment.domain.valueobject.PaymentRequest;
import com.railway.payment.failure.BusinessFailure;
import com.railway.payment.failure.Result;
import com.railway.payment.payment.gateway.GatewayChargeRequest;
import com.railway.payment.payment.gateway.GatewayChargeResponse;
import com.railway.payment.payment.gateway.PaymentGateway;

/**
 * Common interface for payment-method-specific validation, masking, and gateway dispatch.
 */
public interface PaymentProcessor {

    PaymentMethod supportedMethod();

    /**
     * Validates non-sensitive instrument descriptors (UPI handle, masked card suffix, bank code, wallet name).
     */
    Result<String, BusinessFailure> validateAndMask(PaymentRequest request);

    default GatewayChargeResponse process(Payment payment, PaymentGateway gateway) {
        GatewayChargeRequest chargeRequest = new GatewayChargeRequest(
                payment.getPaymentId(),
                payment.getBookingId(),
                payment.getAmount(),
                payment.getPaymentMethod(),
                payment.getMaskedInstrument(),
                payment.getIdempotencyKey()
        );
        return gateway.charge(chargeRequest);
    }
}
