package com.railway.infrastructure.outbox;

import com.railway.infrastructure.concurrency.MutableStateClassification;
import com.railway.infrastructure.monitoring.RailwayMetrics;
import com.railway.infrastructure.persistence.entity.OutboxEventEntity;
import com.railway.infrastructure.persistence.jpa.OutboxEventJpaRepository;
import com.railway.infrastructure.persistence.mapper.OutboxEventMapper;
import com.railway.payment.outbox.EventConsumer;
import com.railway.payment.outbox.OutboxEvent;
import com.railway.payment.outbox.OutboxEventType;
import com.railway.payment.outbox.OutboxPublisher;
import com.railway.payment.outbox.OutboxRepository;
import com.railway.validation.Contract;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Production Transactional Outbox Publisher &amp; Relay Worker integrating Part 2's
 * {@link OutboxPublisher} with durable PostgreSQL persistence.
 * <p>
 * Delivery semantics: <b>at-least-once</b> durable delivery (NOT magical exactly-once transport).
 * Consumers use {@link PersistentIdempotentEventConsumer} to achieve idempotent side effects.
 */
@Service
@Primary
public class DurableOutboxService implements OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(DurableOutboxService.class);

    @MutableStateClassification(value = MutableStateClassification.StateCategory.IMMUTABLE)
    private final OutboxRepository outboxRepository;

    @MutableStateClassification(value = MutableStateClassification.StateCategory.IMMUTABLE)
    private final OutboxEventJpaRepository outboxJpa;

    @MutableStateClassification(value = MutableStateClassification.StateCategory.IMMUTABLE)
    private final OutboxEventMapper mapper;

    @MutableStateClassification(value = MutableStateClassification.StateCategory.IMMUTABLE)
    private final PersistentIdempotentEventConsumer persistentConsumer;

    @MutableStateClassification(value = MutableStateClassification.StateCategory.IMMUTABLE)
    private final RailwayMetrics metrics;

    @MutableStateClassification(value = MutableStateClassification.StateCategory.IMMUTABLE)
    private final DataSource dataSource;

    @MutableStateClassification(value = MutableStateClassification.StateCategory.IMMUTABLE)
    private final TransactionTemplate txTemplate;

    @MutableStateClassification(value = MutableStateClassification.StateCategory.IMMUTABLE)
    private final Clock clock;

    @MutableStateClassification(value = MutableStateClassification.StateCategory.IMMUTABLE)
    private final int batchSize;

    @MutableStateClassification(value = MutableStateClassification.StateCategory.IMMUTABLE)
    private final int maxRetries;

    @MutableStateClassification(value = MutableStateClassification.StateCategory.IMMUTABLE)
    private final List<EventConsumer> consumers = new CopyOnWriteArrayList<>();

    public DurableOutboxService(OutboxRepository outboxRepository,
                                OutboxEventJpaRepository outboxJpa,
                                OutboxEventMapper mapper,
                                PersistentIdempotentEventConsumer persistentConsumer,
                                RailwayMetrics metrics,
                                DataSource dataSource,
                                PlatformTransactionManager txManager,
                                Clock clock,
                                @Value("${railway.infrastructure.outbox.batch-size:25}") int batchSize,
                                @Value("${railway.infrastructure.outbox.max-retries:3}") int maxRetries) {
        this.outboxRepository = outboxRepository;
        this.outboxJpa = outboxJpa;
        this.mapper = mapper;
        this.persistentConsumer = persistentConsumer;
        this.metrics = metrics;
        this.dataSource = dataSource;
        this.txTemplate = new TransactionTemplate(txManager);
        this.clock = clock;
        this.batchSize = Math.max(1, batchSize);
        this.maxRetries = Math.max(1, maxRetries);
        this.consumers.add(persistentConsumer);
    }

    @Override
    @Transactional
    public OutboxEvent record(OutboxEventType eventType, String aggregateId, String payload) {
        OutboxEvent event = OutboxEvent.pending(eventType, aggregateId, payload, clock.instant());
        return outboxRepository.save(event);
    }

    @Override
    public void subscribe(EventConsumer consumer) {
        if (consumer != null) {
            consumers.add(consumer);
        }
    }

    @Scheduled(fixedDelayString = "${railway.infrastructure.outbox.poll-interval-ms:1000}")
    public void scheduledRelay() {
        publishPending();
    }

    @Override
    public int publishPending() {
        Integer count = txTemplate.execute(status -> publishPendingBatchInTx());
        return count != null ? count : 0;
    }

    private int publishPendingBatchInTx() {
        List<OutboxEventEntity> batch = claimPendingBatch();
        int published = 0;

        for (OutboxEventEntity entity : batch) {
            OutboxEvent event = mapper.toDomain(entity);
            try {
                for (EventConsumer consumer : consumers) {
                    consumer.accept(event);
                }
                OutboxEvent done = event.markPublished();
                outboxRepository.save(done);
                metrics.recordOutboxDelay(Duration.between(event.createdAt(), clock.instant()));
                published++;
            } catch (Exception ex) {
                OutboxEvent failed = event.markFailed(ex.getMessage(), maxRetries);
                outboxRepository.save(failed);
                log.warn("Outbox delivery failed for event={} (retry={}/{}): {}",
                        event.eventId(), failed.retryCount(), maxRetries, ex.getMessage());
            }
        }
        return published;
    }

    private List<OutboxEventEntity> claimPendingBatch() {
        if (isPostgreSql()) {
            return outboxJpa.claimPendingBatchSkipLocked(batchSize);
        }
        return outboxJpa.findPendingBatchForUpdate(PageRequest.of(0, batchSize));
    }

    private boolean isPostgreSql() {
        try (Connection conn = dataSource.getConnection()) {
            String product = conn.getMetaData().getDatabaseProductName();
            return product != null && product.toLowerCase().contains("postgres");
        } catch (Exception ex) {
            return false;
        }
    }

    /**
     * Simulates an abrupt crash mid-batch (after first event succeeds and second event throws),
     * then runs recovery pass to verify committed events are never lost and processed idempotently.
     */
    public CrashRecoveryReport demonstrateCrashRecovery(String aggregateId) {
        Contract.requireNonBlank(aggregateId, "aggregateId");
        // Drain any pre-existing backlog before isolating this batch simulation
        publishPending();
        OutboxEvent e1 = record(OutboxEventType.BOOKING_CREATED, aggregateId, "step=1");
        OutboxEvent e2 = record(OutboxEventType.SEAT_ALLOCATED, aggregateId, "step=2");
        OutboxEvent e3 = record(OutboxEventType.PAYMENT_SUCCEEDED, aggregateId, "step=3");

        int deliveredBeforeCrash = 0;
        boolean crashTriggered = false;
        List<OutboxEvent> batch = List.of(e1, e2, e3);
        for (int i = 0; i < batch.size(); i++) {
            OutboxEvent ev = batch.get(i);
            try {
                if (i == 1) {
                    throw new IllegalStateException("Simulated JVM crash / broker outage mid-batch");
                }
                persistentConsumer.accept(ev);
                outboxRepository.save(ev.markPublished());
                deliveredBeforeCrash++;
            } catch (Exception crashEx) {
                crashTriggered = true;
                outboxRepository.save(ev.markFailed(crashEx.getMessage(), maxRetries));
                // Stop processing remaining batch (e3 remains PENDING in DB!)
                break;
            }
        }

        // Recovery after restart: publishPending() picks up FAILED e2 and PENDING e3
        int recoveredCount = publishPending();
        int duplicateIgnoredCount = 0;
        try {
            // Simulate duplicate delivery of already-processed e1
            boolean applied = persistentConsumer.acceptWithHandler(e1, ev -> {});
            if (!applied) {
                duplicateIgnoredCount++;
            }
        } catch (Exception ignored) {
        }

        return new CrashRecoveryReport(
                3,
                deliveredBeforeCrash,
                crashTriggered,
                recoveredCount,
                duplicateIgnoredCount,
                outboxRepository.findByAggregateId(aggregateId)
        );
    }

    public record CrashRecoveryReport(
            int totalCommittedEvents,
            int deliveredBeforeCrash,
            boolean crashSimulatedMidBatch,
            int recoveredAfterRestart,
            int duplicateDeliveriesIgnored,
            List<OutboxEvent> finalEventStates
    ) {
    }
}
