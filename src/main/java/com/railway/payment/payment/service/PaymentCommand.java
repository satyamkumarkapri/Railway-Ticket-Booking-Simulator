package com.railway.payment.payment.service;

import com.railway.payment.domain.valueobject.PaymentId;
import com.railway.payment.domain.valueobject.PaymentRequest;
import com.railway.payment.domain.valueobject.PaymentResult;
import com.railway.payment.failure.RailwayPaymentFailure;
import com.railway.payment.failure.Result;

/**
 * Command Pattern encapsulating payment operations for queuing, auditing, and orchestration.
 */
@FunctionalInterface
public interface PaymentCommand<R> {

    Result<R, RailwayPaymentFailure> execute();

    static PaymentCommand<PaymentResult> initiate(PaymentService service, PaymentRequest request) {
        return () -> service.initiatePayment(request);
    }

    static PaymentCommand<PaymentResult> verify(PaymentService service, PaymentId paymentId) {
        return () -> service.verifyPayment(paymentId);
    }

    static PaymentCommand<PaymentResult> cancel(PaymentService service, PaymentId paymentId, String reason) {
        return () -> service.cancelPayment(paymentId, reason);
    }
}
