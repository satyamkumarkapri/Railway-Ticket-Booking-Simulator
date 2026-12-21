package com.railway.payment.repository;

import com.railway.domain.identifier.BookingId;
import com.railway.payment.domain.model.Payment;
import com.railway.payment.domain.valueobject.IdempotencyKey;
import com.railway.payment.domain.valueobject.PaymentId;
import com.railway.payment.domain.valueobject.TransactionReference;
import com.railway.validation.Contract;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe in-memory {@link PaymentRepository} for Part 2 simulation and testing.
 */
public class InMemoryPaymentRepository implements PaymentRepository {

    private final ConcurrentHashMap<String, Payment> byId = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Payment> byIdempotencyKey = new ConcurrentHashMap<>();

    @Override
    public Payment save(Payment payment) {
        Contract.requireNonNull(payment, "payment");
        byId.put(payment.getPaymentId().value(), payment);
        byIdempotencyKey.put(payment.getIdempotencyKey().value(), payment);
        return payment;
    }

    @Override
    public Optional<Payment> findById(PaymentId paymentId) {
        if (paymentId == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(byId.get(paymentId.value()));
    }

    @Override
    public List<Payment> findByBookingId(BookingId bookingId) {
        if (bookingId == null) {
            return List.of();
        }
        return byId.values().stream()
                .filter(p -> p.getBookingId().equals(bookingId))
                .sorted(Comparator.comparing(Payment::getCreatedAt))
                .toList();
    }

    @Override
    public Optional<Payment> findByIdempotencyKey(IdempotencyKey idempotencyKey) {
        if (idempotencyKey == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(byIdempotencyKey.get(idempotencyKey.value()));
    }

    @Override
    public Optional<Payment> findByTransactionReference(TransactionReference reference) {
        if (reference == null) {
            return Optional.empty();
        }
        return byId.values().stream()
                .filter(p -> reference.equals(p.getTransactionReference()))
                .findFirst();
    }

    @Override
    public List<Payment> findAll() {
        return byId.values().stream()
                .sorted(Comparator.comparing(Payment::getCreatedAt))
                .toList();
    }
}
