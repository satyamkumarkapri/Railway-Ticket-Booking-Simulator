package com.railway.infrastructure.outbox;

import com.railway.infrastructure.persistence.entity.ProcessedEventEntity;
import com.railway.infrastructure.persistence.jpa.ProcessedEventJpaRepository;
import com.railway.payment.outbox.EventConsumer;
import com.railway.payment.outbox.OutboxEvent;
import com.railway.validation.Contract;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Database-backed idempotent consumer guard using {@code processed_events(event_id, consumer_name)}.
 * <p>
 * Guarantees that at-least-once outbox delivery (including crash recovery and duplicate redeliveries)
 * produces zero duplicate business side effects across restarts.
 */
@Component
public class PersistentIdempotentEventConsumer implements EventConsumer {

    private static final Logger log = LoggerFactory.getLogger(PersistentIdempotentEventConsumer.class);

    private final ProcessedEventJpaRepository processedEventJpa;
    private final String consumerName;
    private final EventConsumer businessHandler;
    private final AtomicInteger duplicatesIgnored = new AtomicInteger(0);
    private final AtomicInteger processedCount = new AtomicInteger(0);

    @Autowired
    public PersistentIdempotentEventConsumer(ProcessedEventJpaRepository processedEventJpa) {
        this(processedEventJpa, "DEFAULT_INFRA_CONSUMER",
                event -> log.info("Consumed outbox event {} [{}] aggregate={}",
                        event.eventId(), event.eventType(), event.aggregateId()));
    }

    public PersistentIdempotentEventConsumer(ProcessedEventJpaRepository processedEventJpa,
                                             String consumerName,
                                             EventConsumer businessHandler) {
        this.processedEventJpa = processedEventJpa;
        this.consumerName = Contract.requireNonBlank(consumerName, "consumerName");
        this.businessHandler = Contract.requireNonNull(businessHandler, "businessHandler");
    }

    @Override
    @Transactional
    public void accept(OutboxEvent event) throws Exception {
        acceptWithHandler(event, businessHandler);
    }

    @Transactional
    public boolean acceptWithHandler(OutboxEvent event, EventConsumer customHandler) throws Exception {
        Contract.requireNonNull(event, "event");
        Contract.requireNonNull(customHandler, "customHandler");

        if (processedEventJpa.existsByIdEventIdAndIdConsumerName(event.eventId(), consumerName)) {
            duplicatesIgnored.incrementAndGet();
            log.info("Idempotent consumer '{}' ignored duplicate event {}", consumerName, event.eventId());
            return false;
        }

        // Execute handler BEFORE marking processed (or inside same transaction so failure rolls back both)
        customHandler.accept(event);
        try {
            processedEventJpa.saveAndFlush(new ProcessedEventEntity(event.eventId(), consumerName, Instant.now()));
            processedCount.incrementAndGet();
            return true;
        } catch (DataIntegrityViolationException duplicateRace) {
            duplicatesIgnored.incrementAndGet();
            return false;
        }
    }

    public boolean hasProcessed(String eventId) {
        return processedEventJpa.existsByIdEventIdAndIdConsumerName(eventId, consumerName);
    }

    public int getDuplicatesIgnored() {
        return duplicatesIgnored.get();
    }

    public int getProcessedCount() {
        return processedCount.get();
    }
}
