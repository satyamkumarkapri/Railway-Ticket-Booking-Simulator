package com.railway.infrastructure.persistence.jpa;

import com.railway.infrastructure.persistence.entity.ProcessedEventEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedEventJpaRepository
        extends JpaRepository<ProcessedEventEntity, ProcessedEventEntity.ProcessedEventId> {

    boolean existsByIdEventIdAndIdConsumerName(String eventId, String consumerName);
}
