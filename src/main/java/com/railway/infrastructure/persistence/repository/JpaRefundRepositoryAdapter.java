package com.railway.infrastructure.persistence.repository;

import com.railway.domain.identifier.BookingId;
import com.railway.infrastructure.persistence.entity.RefundEntity;
import com.railway.infrastructure.persistence.jpa.RefundJpaRepository;
import com.railway.infrastructure.persistence.mapper.RefundMapper;
import com.railway.payment.domain.model.Refund;
import com.railway.payment.domain.valueobject.IdempotencyKey;
import com.railway.payment.domain.valueobject.PaymentId;
import com.railway.payment.domain.valueobject.RefundId;
import com.railway.payment.repository.RefundRepository;
import com.railway.validation.Contract;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Repository
public class JpaRefundRepositoryAdapter implements RefundRepository {

    private final RefundJpaRepository jpaRepository;
    private final RefundMapper mapper;

    public JpaRefundRepositoryAdapter(RefundJpaRepository jpaRepository, RefundMapper mapper) {
        this.jpaRepository = jpaRepository;
        this.mapper = mapper;
    }

    @Override
    @Transactional
    public Refund save(Refund refund) {
        Contract.requireNonNull(refund, "refund");
        RefundEntity entity = jpaRepository.findById(refund.getRefundId().value())
                .map(existing -> {
                    existing.updateState(
                            refund.getTransactionReference() != null ? refund.getTransactionReference().value() : null,
                            refund.getStatus(),
                            refund.getFailureReason(),
                            refund.getUpdatedAt()
                    );
                    return existing;
                })
                .orElseGet(() -> mapper.toNewEntity(refund));
        return mapper.toDomain(jpaRepository.saveAndFlush(entity));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Refund> findById(RefundId refundId) {
        if (refundId == null) {
            return Optional.empty();
        }
        return jpaRepository.findById(refundId.value()).map(mapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Refund> findByPaymentId(PaymentId paymentId) {
        if (paymentId == null) {
            return List.of();
        }
        return jpaRepository.findByPaymentIdOrderByCreatedAtAsc(paymentId.value())
                .stream().map(mapper::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Refund> findByBookingId(BookingId bookingId) {
        if (bookingId == null) {
            return List.of();
        }
        return jpaRepository.findByBookingIdOrderByCreatedAtAsc(bookingId.value())
                .stream().map(mapper::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Refund> findByIdempotencyKey(IdempotencyKey idempotencyKey) {
        if (idempotencyKey == null) {
            return Optional.empty();
        }
        return jpaRepository.findByIdempotencyKey(idempotencyKey.value()).map(mapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Refund> findAll() {
        return jpaRepository.findAllByOrderByCreatedAtAsc().stream().map(mapper::toDomain).toList();
    }
}
