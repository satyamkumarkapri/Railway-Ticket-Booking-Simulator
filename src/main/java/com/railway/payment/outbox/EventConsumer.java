package com.railway.payment.outbox;

/**
 * Functional consumer processing an {@link OutboxEvent}.
 */
@FunctionalInterface
public interface EventConsumer {
    void accept(OutboxEvent event) throws Exception;
}
