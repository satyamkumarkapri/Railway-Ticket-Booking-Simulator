package com.railway.payment.outbox;

import java.util.List;
import java.util.Optional;

/**
 * Persistence contract for the outbox table.
 * <p>
 * <b>Production Reliability Contract for Part 3:</b>
 * Insert/update domain rows (e.g., {@code payments}, {@code refunds}) AND call {@link #save(OutboxEvent)}
 * inside the <b>same ACID database transaction</b>. Use {@code SELECT ... FOR UPDATE SKIP LOCKED}
 * when polling pending events across multiple relay workers to guarantee at-least-once delivery.
 */
public interface OutboxRepository {

    OutboxEvent save(OutboxEvent event);

    Optional<OutboxEvent> findById(String eventId);

    List<OutboxEvent> findPendingOrRetryable();

    List<OutboxEvent> findByAggregateId(String aggregateId);

    List<OutboxEvent> findAll();
}
