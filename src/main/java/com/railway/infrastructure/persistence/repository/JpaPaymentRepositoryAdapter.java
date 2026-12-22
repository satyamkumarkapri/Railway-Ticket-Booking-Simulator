package com.railway.infrastructure.persistence.repository;

import com.railway.domain.identifier.BookingId;
import com.railway.infrastructure.persistence.entity.PaymentEntity;
import com.railway.infrastructure.persistence.jpa.PaymentJpaRepository;
import com.railway.infrastructure.persistence.mapper.PaymentMapper;
import com.railway.payment.domain.model.Payment;
import com.railway.payment.domain.valueobject.IdempotencyKey;
import com.railway.payment.domain.valueobject.PaymentId;
import com.railway.payment.domain.valueobject.TransactionReference;
import com.railway.payment.repository.PaymentRepository;
import com.railway.validation.Contract;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Repository
public class JpaPaymentRepositoryAdapter implements PaymentRepository {

    private final PaymentJpaRepository jpaRepository;
    private final PaymentMapper mapper;

    public JpaPaymentRepositoryAdapter(PaymentJpaRepository jpaRepository, PaymentMapper mapper) {
        this.jpaRepository = jpaRepository;
        this.mapper = mapper;
    }

    @Override
    @Transactional
    public Payment save(Payment payment) {
        Contract.requireNonNull(payment, "payment");
        PaymentEntity entity = jpaRepository.findById(payment.getPaymentId().value())
                .map(existing -> {
                    existing.updateState(
                            payment.getRefundedAmount().getAmountInPaise(),
                            payment.getTransactionReference() != null ? payment.getTransactionReference().value() : null,
                            payment.getStatus(),
                            payment.getFailureReason(),
                            payment.getAttemptCount(),
                            payment.getUpdatedAt()
                    );
                    return existing;
                })
                .orElseGet(() -> mapper.toNewEntity(payment));
        return mapper.toDomain(jpaRepository.saveAndFlush(entity));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Payment> findById(PaymentId paymentId) {
        if (paymentId == null) {
            return Optional.empty();
        }
        return jpaRepository.findById(paymentId.value()).map(mapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Payment> findByBookingId(BookingId bookingId) {
        if (bookingId == null) {
            return List.of();
        }
        return jpaRepository.findByBookingIdOrderByCreatedAtAsc(bookingId.value())
                .stream().map(mapper::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Payment> findByIdempotencyKey(IdempotencyKey idempotencyKey) {
        if (idempotencyKey == null) {
            return Optional.empty();
        }
        return jpaRepository.findByIdempotencyKey(idempotencyKey.value()).map(mapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Payment> findByTransactionReference(TransactionReference reference) {
        if (reference == null) {
            return Optional.empty();
        }
        return jpaRepository.findByTransactionReference(reference.value()).map(mapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Payment> findAll() {
        return jpaRepository.findAllByOrderByCreatedAtAsc().stream().map(mapper::toDomain).toList();
    }
}
