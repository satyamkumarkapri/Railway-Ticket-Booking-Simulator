package com.railway.payment.refund;

import com.railway.domain.identifier.BookingId;
import com.railway.payment.domain.model.Refund;
import com.railway.payment.domain.valueobject.PaymentId;
import com.railway.payment.domain.valueobject.RefundId;
import com.railway.payment.domain.valueobject.RefundRequest;
import com.railway.payment.failure.RailwayPaymentFailure;
import com.railway.payment.failure.Result;

import java.util.List;
import java.util.Optional;

/**
 * Stable contract for full, partial, and reversal refund operations.
 */
public interface RefundService {

    Result<Refund, RailwayPaymentFailure> processRefund(RefundRequest request);

    Result<Refund, RailwayPaymentFailure> reverseFailedPayment(PaymentId paymentId, String reason);

    Result<Refund, RailwayPaymentFailure> reconcileRefund(RefundId refundId);

    Optional<Refund> findRefundById(RefundId refundId);

    List<Refund> getRefundHistoryForPayment(PaymentId paymentId);

    List<Refund> getRefundHistoryForBooking(BookingId bookingId);

    List<Refund> getAllRefunds();
}
