package com.railway.infrastructure.outbox;

import com.railway.infrastructure.support.AbstractPostgresIntegrationTest;
import com.railway.payment.domain.enums.OutboxStatus;
import com.railway.payment.outbox.OutboxEvent;
import com.railway.payment.outbox.OutboxEventType;
import com.railway.payment.outbox.OutboxRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class OutboxPersistenceAndRecoveryTest extends AbstractPostgresIntegrationTest {

    @Autowired private DurableOutboxService outboxService;
    @Autowired private PersistentIdempotentEventConsumer idempotentConsumer;
    @Autowired private OutboxRepository outboxRepository;

    @Test
    void outboxPersistsEventsAndRecoversAfterSimulatedCrashMidBatch() {
        String aggId = "AGG-CRASH-" + UUID.randomUUID().toString().substring(0, 8);
        var report = outboxService.demonstrateCrashRecovery(aggId);

        assertEquals(3, report.totalCommittedEvents());
        assertEquals(1, report.deliveredBeforeCrash());
        assertTrue(report.crashSimulatedMidBatch());
        assertEquals(2, report.recoveredAfterRestart());
        assertEquals(1, report.duplicateDeliveriesIgnored());

        List<OutboxEvent> stored = outboxRepository.findByAggregateId(aggId);
        assertEquals(3, stored.size());
        assertTrue(stored.stream().allMatch(e -> e.processingStatus() == OutboxStatus.PUBLISHED));
    }

    @Test
    void duplicateOutboxDeliveryHasZeroDuplicateSideEffects() throws Exception {
        OutboxEvent evt = outboxService.record(
                OutboxEventType.PAYMENT_SUCCEEDED,
                "PAY-DUP-" + UUID.randomUUID().toString().substring(0, 6),
                "amount=50000"
        );

        AtomicInteger counter = new AtomicInteger(0);
        boolean firstApplied = idempotentConsumer.acceptWithHandler(evt, e -> counter.incrementAndGet());
        boolean secondApplied = idempotentConsumer.acceptWithHandler(evt, e -> counter.incrementAndGet());
        boolean thirdApplied = idempotentConsumer.acceptWithHandler(evt, e -> counter.incrementAndGet());

        assertTrue(firstApplied);
        assertFalse(secondApplied);
        assertFalse(thirdApplied);
        assertEquals(1, counter.get());
        assertTrue(idempotentConsumer.hasProcessed(evt.eventId()));
    }
}
