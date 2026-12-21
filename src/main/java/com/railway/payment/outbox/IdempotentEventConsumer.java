package com.railway.payment.outbox;

import com.railway.validation.Contract;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Idempotent event consumer decorator guaranteeing duplicate deliveries of the same
 * {@code eventId} produce zero duplicate side effects (essential for at-least-once outbox relays).
 */
public class IdempotentEventConsumer implements EventConsumer {

    private static final Logger log = LoggerFactory.getLogger(IdempotentEventConsumer.class);

    private final EventConsumer delegate;
    private final Set<String> processedEventIds = ConcurrentHashMap.newKeySet();
    private final AtomicInteger duplicatesIgnored = new AtomicInteger();

    public IdempotentEventConsumer(EventConsumer delegate) {
        this.delegate = Contract.requireNonNull(delegate, "delegate");
    }

    @Override
    public void accept(OutboxEvent event) throws Exception {
        Contract.requireNonNull(event, "event");
        if (!processedEventIds.add(event.eventId())) {
            duplicatesIgnored.incrementAndGet();
            log.info("Ignored duplicate outbox event delivery: {} ({})", event.eventId(), event.eventType());
            return;
        }
        try {
            delegate.accept(event);
        } catch (Exception ex) {
            // Allow safe retry if downstream processing threw before completing.
            processedEventIds.remove(event.eventId());
            throw ex;
        }
    }

    public boolean hasProcessed(String eventId) {
        return eventId != null && processedEventIds.contains(eventId);
    }

    public int getProcessedCount() {
        return processedEventIds.size();
    }

    public int getDuplicatesIgnored() {
        return duplicatesIgnored.get();
    }
}
