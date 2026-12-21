package com.railway.payment.repository;

import com.railway.domain.identifier.BookingId;
import com.railway.payment.domain.model.Refund;
import com.railway.payment.domain.valueobject.IdempotencyKey;
import com.railway.payment.domain.valueobject.PaymentId;
import com.railway.payment.domain.valueobject.RefundId;
import com.railway.validation.Contract;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe in-memory {@link RefundRepository} for Part 2 simulation and testing.
 */
public class InMemoryRefundRepository implements RefundRepository {

    private final ConcurrentHashMap<String, Refund> byId = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Refund> byIdempotencyKey = new ConcurrentHashMap<>();

    @Override
    public Refund save(Refund refund) {
        Contract.requireNonNull(refund, "refund");
        byId.put(refund.getRefundId().value(), refund);
        byIdempotencyKey.put(refund.getIdempotencyKey().value(), refund);
        return refund;
    }

    @Override
    public Optional<Refund> findById(RefundId refundId) {
        if (refundId == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(byId.get(refundId.value()));
    }

    @Override
    public List<Refund> findByPaymentId(PaymentId paymentId) {
        if (paymentId == null) {
            return List.of();
        }
        return byId.values().stream()
                .filter(r -> r.getPaymentId().equals(paymentId))
                .sorted(Comparator.comparing(Refund::getCreatedAt))
                .toList();
    }

    @Override
    public List<Refund> findByBookingId(BookingId bookingId) {
        if (bookingId == null) {
            return List.of();
        }
        return byId.values().stream()
                .filter(r -> r.getBookingId().equals(bookingId))
                .sorted(Comparator.comparing(Refund::getCreatedAt))
                .toList();
    }

    @Override
    public Optional<Refund> findByIdempotencyKey(IdempotencyKey idempotencyKey) {
        if (idempotencyKey == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(byIdempotencyKey.get(idempotencyKey.value()));
    }

    @Override
    public List<Refund> findAll() {
        return byId.values().stream()
                .sorted(Comparator.comparing(Refund::getCreatedAt))
                .toList();
    }
}
