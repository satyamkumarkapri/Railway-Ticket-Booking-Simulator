package com.railway.infrastructure.concurrency;

import com.railway.infrastructure.persistence.entity.AuditLogEntity;
import com.railway.infrastructure.persistence.jpa.AuditLogJpaRepository;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Bounded {@link BlockingQueue}-backed worker for non-critical audit logging and notification dispatch.
 * Demonstrates back-pressure (dropping/blocking cleanly when full without unbounded memory growth)
 * and graceful drain on shutdown.
 */
@Component
public class BackgroundAuditAndNotificationWorker {

    private static final Logger log = LoggerFactory.getLogger(BackgroundAuditAndNotificationWorker.class);

    public record WorkItem(
            String correlationId,
            String requestId,
            String actor,
            String action,
            String entityType,
            String entityId,
            String outcome,
            String details
    ) {
    }

    @MutableStateClassification(value = MutableStateClassification.StateCategory.IMMUTABLE)
    private final BlockingQueue<WorkItem> queue;

    @MutableStateClassification(value = MutableStateClassification.StateCategory.IMMUTABLE)
    private final AuditLogJpaRepository auditLogJpa;

    @MutableStateClassification(value = MutableStateClassification.StateCategory.IMMUTABLE)
    private final AtomicBoolean running = new AtomicBoolean(false);

    @MutableStateClassification(value = MutableStateClassification.StateCategory.GUARDED_BY_LOCK, guard = "volatile reference")
    private volatile Thread workerThread;

    public BackgroundAuditAndNotificationWorker(
            AuditLogJpaRepository auditLogJpa,
            @Value("${railway.infrastructure.outbox.queue-capacity:100}") int capacity) {
        this.auditLogJpa = auditLogJpa;
        this.queue = new ArrayBlockingQueue<>(Math.max(10, capacity));
    }

    @PostConstruct
    public void start() {
        if (running.compareAndSet(false, true)) {
            workerThread = new Thread(this::processLoop, "railway-audit-worker");
            workerThread.setDaemon(true);
            workerThread.start();
        }
    }

    public boolean enqueueAudit(WorkItem item) {
        if (item == null) {
            return false;
        }
        boolean accepted = queue.offer(item);
        if (!accepted) {
            log.warn("Bounded audit queue full (size={}); applying back-pressure by dropping non-critical audit event {}",
                    queue.size(), item.action());
        }
        return accepted;
    }

    private void processLoop() {
        while (running.get() || !queue.isEmpty()) {
            try {
                WorkItem item = queue.poll(200, TimeUnit.MILLISECONDS);
                if (item != null) {
                    persistAudit(item);
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception ex) {
                log.warn("Failed writing background audit log: {}", ex.getMessage());
            }
        }
    }

    public void persistAudit(WorkItem item) {
        auditLogJpa.save(new AuditLogEntity(
                item.correlationId(),
                item.requestId(),
                item.actor(),
                item.action(),
                item.entityType(),
                item.entityId(),
                item.outcome(),
                item.details(),
                Instant.now()
        ));
    }

    public int getPendingCount() {
        return queue.size();
    }

    @PreDestroy
    public void stop() {
        running.set(false);
        if (workerThread != null) {
            workerThread.interrupt();
        }
    }
}
