package com.railway.payment.outbox;

import com.railway.validation.Contract;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Default {@link OutboxPublisher} persisting events into {@link OutboxRepository},
 * delivering them to subscribed consumers, retrying failures, and moving exhausted events
 * to {@code DEAD_LETTER}.
 */
public class DefaultOutboxPublisher implements OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(DefaultOutboxPublisher.class);

    private final OutboxRepository repository;
    private final Clock clock;
    private final int maxRetries;
    private final List<EventConsumer> consumers = new CopyOnWriteArrayList<>();

    public DefaultOutboxPublisher(OutboxRepository repository) {
        this(repository, Clock.systemUTC(), 3);
    }

    public DefaultOutboxPublisher(OutboxRepository repository, Clock clock, int maxRetries) {
        this.repository = Contract.requireNonNull(repository, "outboxRepository");
        this.clock = Contract.requireNonNull(clock, "clock");
        Contract.require(maxRetries >= 1, "maxRetries must be >= 1");
        this.maxRetries = maxRetries;
    }

    @Override
    public OutboxEvent record(OutboxEventType eventType, String aggregateId, String payload) {
        OutboxEvent event = OutboxEvent.pending(eventType, aggregateId, payload, clock.instant());
        repository.save(event);
        log.debug("Recorded outbox event {} [{}] for aggregate {}",
                event.eventId(), eventType, aggregateId);
        return event;
    }

    @Override
    public void subscribe(EventConsumer consumer) {
        if (consumer != null) {
            consumers.add(consumer);
        }
    }

    @Override
    public int publishPending() {
        List<OutboxEvent> pending = repository.findPendingOrRetryable();
        int publishedCount = 0;

        for (OutboxEvent event : pending) {
            try {
                for (EventConsumer consumer : consumers) {
                    consumer.accept(event);
                }
                repository.save(event.markPublished());
                publishedCount++;
                log.debug("Published outbox event {} [{}]", event.eventId(), event.eventType());
            } catch (Exception ex) {
                OutboxEvent failed = event.markFailed(ex.getMessage(), maxRetries);
                repository.save(failed);
                log.warn("Failed delivering outbox event {} (attempt {}/{}): {}",
                        event.eventId(), failed.retryCount(), maxRetries, ex.getMessage());
            }
        }
        return publishedCount;
    }

    public OutboxRepository getRepository() {
        return repository;
    }
}
