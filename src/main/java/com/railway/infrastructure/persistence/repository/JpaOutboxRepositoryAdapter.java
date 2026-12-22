package com.railway.infrastructure.persistence.repository;

import com.railway.infrastructure.persistence.entity.OutboxEventEntity;
import com.railway.infrastructure.persistence.jpa.OutboxEventJpaRepository;
import com.railway.infrastructure.persistence.mapper.OutboxEventMapper;
import com.railway.payment.domain.enums.OutboxStatus;
import com.railway.payment.outbox.OutboxEvent;
import com.railway.payment.outbox.OutboxRepository;
import com.railway.validation.Contract;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public class JpaOutboxRepositoryAdapter implements OutboxRepository {

    private final OutboxEventJpaRepository jpaRepository;
    private final OutboxEventMapper mapper;

    public JpaOutboxRepositoryAdapter(OutboxEventJpaRepository jpaRepository, OutboxEventMapper mapper) {
        this.jpaRepository = jpaRepository;
        this.mapper = mapper;
    }

    @Override
    @Transactional
    public OutboxEvent save(OutboxEvent event) {
        Contract.requireNonNull(event, "outboxEvent");
        OutboxEventEntity entity = jpaRepository.findById(event.eventId())
                .map(existing -> {
                    Instant publishedAt = event.processingStatus() == OutboxStatus.PUBLISHED
                            ? (existing.getPublishedAt() != null ? existing.getPublishedAt() : Instant.now())
                            : null;
                    existing.updateDeliveryState(
                            event.processingStatus(),
                            event.retryCount(),
                            event.lastError(),
                            publishedAt
                    );
                    return existing;
                })
                .orElseGet(() -> mapper.toNewEntity(event, mapper.inferAggregateType(event.eventType())));
        return mapper.toDomain(jpaRepository.saveAndFlush(entity));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<OutboxEvent> findById(String eventId) {
        if (eventId == null) {
            return Optional.empty();
        }
        return jpaRepository.findById(eventId).map(mapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<OutboxEvent> findPendingOrRetryable() {
        return jpaRepository.findPendingOrRetryable().stream().map(mapper::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<OutboxEvent> findByAggregateId(String aggregateId) {
        if (aggregateId == null) {
            return List.of();
        }
        return jpaRepository.findByAggregateIdOrderByCreatedAtAsc(aggregateId)
                .stream().map(mapper::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<OutboxEvent> findAll() {
        return jpaRepository.findAllByOrderByCreatedAtAsc().stream().map(mapper::toDomain).toList();
    }
}
