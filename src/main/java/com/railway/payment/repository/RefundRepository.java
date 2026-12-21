package com.railway.payment.repository;

import com.railway.domain.identifier.BookingId;
import com.railway.payment.domain.model.Refund;
import com.railway.payment.domain.valueobject.IdempotencyKey;
import com.railway.payment.domain.valueobject.PaymentId;
import com.railway.payment.domain.valueobject.RefundId;

import java.util.List;
import java.util.Optional;

/**
 * Stable persistence contract for {@link Refund} entities.
 */
public interface RefundRepository {

    Refund save(Refund refund);

    Optional<Refund> findById(RefundId refundId);

    List<Refund> findByPaymentId(PaymentId paymentId);

    List<Refund> findByBookingId(BookingId bookingId);

    Optional<Refund> findByIdempotencyKey(IdempotencyKey idempotencyKey);

    List<Refund> findAll();
}
