package com.railway.infrastructure.persistence.jpa;

import com.railway.infrastructure.persistence.entity.OutboxEventEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface OutboxEventJpaRepository extends JpaRepository<OutboxEventEntity, String> {

    @Query("""
            SELECT o FROM OutboxEventEntity o
            WHERE o.processingStatus IN ('PENDING', 'FAILED')
            ORDER BY o.createdAt ASC
            """)
    List<OutboxEventEntity> findPendingOrRetryable();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT o FROM OutboxEventEntity o
            WHERE o.processingStatus IN ('PENDING', 'FAILED')
            ORDER BY o.createdAt ASC
            """)
    List<OutboxEventEntity> findPendingBatchForUpdate(Pageable pageable);

    @Query(value = """
            SELECT * FROM outbox_events
            WHERE processing_status IN ('PENDING', 'FAILED')
            ORDER BY created_at ASC
            LIMIT :limit
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<OutboxEventEntity> claimPendingBatchSkipLocked(@Param("limit") int limit);

    List<OutboxEventEntity> findByAggregateIdOrderByCreatedAtAsc(String aggregateId);

    List<OutboxEventEntity> findAllByOrderByCreatedAtAsc();
}
