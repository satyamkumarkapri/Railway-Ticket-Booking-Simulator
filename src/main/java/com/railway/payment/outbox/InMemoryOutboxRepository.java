package com.railway.payment.outbox;

import com.railway.payment.domain.enums.OutboxStatus;
import com.railway.validation.Contract;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe in-memory {@link OutboxRepository} for Part 2 simulation and testing.
 */
public class InMemoryOutboxRepository implements OutboxRepository {

    private final ConcurrentHashMap<String, OutboxEvent> store = new ConcurrentHashMap<>();

    @Override
    public OutboxEvent save(OutboxEvent event) {
        Contract.requireNonNull(event, "outboxEvent");
        store.put(event.eventId(), event);
        return event;
    }

    @Override
    public Optional<OutboxEvent> findById(String eventId) {
        if (eventId == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(store.get(eventId));
    }

    @Override
    public List<OutboxEvent> findPendingOrRetryable() {
        return store.values().stream()
                .filter(e -> e.processingStatus() == OutboxStatus.PENDING
                        || e.processingStatus() == OutboxStatus.FAILED)
                .sorted(Comparator.comparing(OutboxEvent::createdAt))
                .toList();
    }

    @Override
    public List<OutboxEvent> findByAggregateId(String aggregateId) {
        if (aggregateId == null) {
            return List.of();
        }
        return store.values().stream()
                .filter(e -> aggregateId.equals(e.aggregateId()))
                .sorted(Comparator.comparing(OutboxEvent::createdAt))
                .toList();
    }

    @Override
    public List<OutboxEvent> findAll() {
        return new ArrayList<>(store.values().stream()
                .sorted(Comparator.comparing(OutboxEvent::createdAt))
                .toList());
    }
}
