package com.railway.payment.repository;

import com.railway.domain.identifier.BookingId;
import com.railway.payment.domain.model.Payment;
import com.railway.payment.domain.valueobject.IdempotencyKey;
import com.railway.payment.domain.valueobject.PaymentId;
import com.railway.payment.domain.valueobject.TransactionReference;

import java.util.List;
import java.util.Optional;

/**
 * Stable persistence contract for {@link Payment} aggregates.
 * Part 3 can implement this using JDBC/JPA without modifying Part 2 domain/service code.
 */
public interface PaymentRepository {

    Payment save(Payment payment);

    Optional<Payment> findById(PaymentId paymentId);

    List<Payment> findByBookingId(BookingId bookingId);

    Optional<Payment> findByIdempotencyKey(IdempotencyKey idempotencyKey);

    Optional<Payment> findByTransactionReference(TransactionReference reference);

    List<Payment> findAll();
}
