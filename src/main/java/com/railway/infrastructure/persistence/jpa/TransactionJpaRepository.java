package com.railway.infrastructure.persistence.jpa;

import com.railway.infrastructure.persistence.entity.TransactionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TransactionJpaRepository extends JpaRepository<TransactionEntity, String> {

    List<TransactionEntity> findByBookingIdOrderByOccurredAtAsc(String bookingId);

    List<TransactionEntity> findByPaymentIdOrderByOccurredAtAsc(String paymentId);

    List<TransactionEntity> findAllByOrderByOccurredAtDesc();
}
