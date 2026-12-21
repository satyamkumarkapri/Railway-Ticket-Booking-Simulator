package com.railway.payment.payment.service;

import com.railway.domain.identifier.BookingId;
import com.railway.payment.domain.enums.PaymentStatus;
import com.railway.payment.domain.model.Payment;
import com.railway.payment.domain.model.Refund;
import com.railway.payment.domain.valueobject.PaymentId;
import com.railway.payment.domain.valueobject.PaymentRequest;
import com.railway.payment.domain.valueobject.PaymentResult;
import com.railway.payment.domain.valueobject.RefundRequest;
import com.railway.payment.failure.RailwayPaymentFailure;
import com.railway.payment.failure.Result;

import java.util.List;
import java.util.Optional;

/**
 * Stable Payment Service contract exposing all required payment & refund operations.
 */
public interface PaymentService {

    Result<PaymentResult, RailwayPaymentFailure> initiatePayment(PaymentRequest request);

    Result<PaymentResult, RailwayPaymentFailure> verifyPayment(PaymentId paymentId);

    Optional<PaymentStatus> getPaymentStatus(PaymentId paymentId);

    Result<PaymentResult, RailwayPaymentFailure> cancelPayment(PaymentId paymentId, String reason);

    Result<Refund, RailwayPaymentFailure> processRefund(RefundRequest request);

    Optional<Payment> findPaymentById(PaymentId paymentId);

    List<Payment> findPaymentsByBookingId(BookingId bookingId);

    List<Payment> getTransactionHistory();
}
