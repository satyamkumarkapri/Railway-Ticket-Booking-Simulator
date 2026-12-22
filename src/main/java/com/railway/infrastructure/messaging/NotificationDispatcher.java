package com.railway.infrastructure.messaging;

import com.railway.infrastructure.concurrency.BoundedAsyncExecutor;
import com.railway.infrastructure.outbox.DurableOutboxService;
import com.railway.payment.outbox.OutboxEvent;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Bounded asynchronous notification consumer subscribed to {@link DurableOutboxService}.
 * Translates internal domain outbox events across an anti-corruption boundary into
 * notification dispatches without blocking database transactions.
 */
@Component
public class NotificationDispatcher {

    private static final Logger log = LoggerFactory.getLogger(NotificationDispatcher.class);

    public record NotificationMessage(String channel, String aggregateId, String summary) {
    }

    private final DurableOutboxService outboxService;
    private final BoundedAsyncExecutor asyncExecutor;
    private final List<NotificationMessage> dispatchedNotifications = new CopyOnWriteArrayList<>();

    public NotificationDispatcher(DurableOutboxService outboxService, BoundedAsyncExecutor asyncExecutor) {
        this.outboxService = outboxService;
        this.asyncExecutor = asyncExecutor;
    }

    @PostConstruct
    void init() {
        outboxService.subscribe(this::onOutboxEvent);
        log.debug("NotificationDispatcher subscribed to DurableOutboxService");
    }

    public void onOutboxEvent(OutboxEvent event) {
        asyncExecutor.runAsync(() -> {
            NotificationMessage msg = new NotificationMessage(
                    "EMAIL/SMS",
                    event.aggregateId(),
                    event.eventType().name() + " -> " + event.payload()
            );
            dispatchedNotifications.add(msg);
            log.info("Dispatched async notification for event {} [{}] agg={}",
                    event.eventId(), event.eventType(), event.aggregateId());
        });
    }

    public List<NotificationMessage> getDispatchedNotifications() {
        return List.copyOf(dispatchedNotifications);
    }
}
