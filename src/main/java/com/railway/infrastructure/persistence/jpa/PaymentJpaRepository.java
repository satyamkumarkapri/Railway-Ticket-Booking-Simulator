package com.railway.infrastructure.persistence.jpa;

import com.railway.infrastructure.persistence.entity.PaymentEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PaymentJpaRepository extends JpaRepository<PaymentEntity, String> {

    List<PaymentEntity> findByBookingIdOrderByCreatedAtAsc(String bookingId);

    Optional<PaymentEntity> findByIdempotencyKey(String idempotencyKey);

    Optional<PaymentEntity> findByTransactionReference(String transactionReference);

    List<PaymentEntity> findAllByOrderByCreatedAtAsc();
}
