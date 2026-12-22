package com.railway.infrastructure.persistence.repository;

import com.railway.domain.identifier.BookingId;
import com.railway.infrastructure.persistence.dto.TransactionHistoryDto;
import com.railway.infrastructure.persistence.entity.TransactionEntity;
import com.railway.infrastructure.persistence.jpa.TransactionJpaRepository;
import com.railway.payment.domain.valueobject.PaymentId;
import com.railway.validation.Contract;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
public class JpaTransactionHistoryAdapter implements TransactionHistoryRepository {

    private final TransactionJpaRepository jpaRepository;

    public JpaTransactionHistoryAdapter(TransactionJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    @Transactional
    public TransactionHistoryDto record(TransactionHistoryDto entry) {
        Contract.requireNonNull(entry, "entry");
        TransactionEntity saved = jpaRepository.saveAndFlush(new TransactionEntity(
                entry.transactionId(),
                entry.bookingId(),
                entry.paymentId(),
                entry.refundId(),
                entry.transactionType(),
                entry.amountPaise(),
                entry.currency(),
                entry.gatewayReference(),
                entry.status(),
                entry.correlationId(),
                entry.occurredAt()
        ));
        return toDto(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<TransactionHistoryDto> findByBookingId(BookingId bookingId) {
        Contract.requireNonNull(bookingId, "bookingId");
        return jpaRepository.findByBookingIdOrderByOccurredAtAsc(bookingId.value())
                .stream().map(this::toDto).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<TransactionHistoryDto> findByPaymentId(PaymentId paymentId) {
        Contract.requireNonNull(paymentId, "paymentId");
        return jpaRepository.findByPaymentIdOrderByOccurredAtAsc(paymentId.value())
                .stream().map(this::toDto).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<TransactionHistoryDto> findAll() {
        return jpaRepository.findAllByOrderByOccurredAtDesc().stream().map(this::toDto).toList();
    }

    private TransactionHistoryDto toDto(TransactionEntity e) {
        return new TransactionHistoryDto(
                e.getTransactionId(),
                e.getBookingId(),
                e.getPaymentId(),
                e.getRefundId(),
                e.getTransactionType(),
                e.getAmountPaise(),
                e.getCurrency(),
                e.getGatewayReference(),
                e.getStatus(),
                e.getCorrelationId(),
                e.getOccurredAt()
        );
    }
}
