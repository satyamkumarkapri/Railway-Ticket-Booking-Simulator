package com.railway.infrastructure.persistence.jpa;

import com.railway.infrastructure.persistence.entity.RefundEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RefundJpaRepository extends JpaRepository<RefundEntity, String> {

    List<RefundEntity> findByPaymentIdOrderByCreatedAtAsc(String paymentId);

    List<RefundEntity> findByBookingIdOrderByCreatedAtAsc(String bookingId);

    Optional<RefundEntity> findByIdempotencyKey(String idempotencyKey);

    List<RefundEntity> findAllByOrderByCreatedAtAsc();
}
