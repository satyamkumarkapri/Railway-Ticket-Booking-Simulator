package com.railway.infrastructure.persistence.entity;

import com.railway.payment.domain.enums.OutboxStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;

@Entity
@Table(name = "outbox_events")
public class OutboxEventEntity {

    @Id
    @Column(name = "event_id", length = 64, nullable = false)
    private String eventId;

    @Column(name = "event_type", length = 64, nullable = false)
    private String eventType;

    @Column(name = "aggregate_type", length = 64, nullable = false)
    private String aggregateType;

    @Column(name = "aggregate_id", length = 64, nullable = false)
    private String aggregateId;

    @Column(name = "payload", nullable = false)
    private String payload;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "processing_status", length = 24, nullable = false)
    private OutboxStatus processingStatus;

    @Column(name = "retry_count", nullable = false)
    private int retryCount;

    @Column(name = "last_error", length = 1000)
    private String lastError;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected OutboxEventEntity() {
    }

    public OutboxEventEntity(String eventId,
                             String eventType,
                             String aggregateType,
                             String aggregateId,
                             String payload,
                             Instant createdAt,
                             OutboxStatus processingStatus,
                             int retryCount,
                             String lastError,
                             Instant publishedAt) {
        this.eventId = eventId;
        this.eventType = eventType;
        this.aggregateType = aggregateType;
        this.aggregateId = aggregateId;
        this.payload = payload;
        this.createdAt = createdAt;
        this.processingStatus = processingStatus;
        this.retryCount = retryCount;
        this.lastError = lastError;
        this.publishedAt = publishedAt;
    }

    public void updateDeliveryState(OutboxStatus status, int retryCount, String lastError, Instant publishedAt) {
        this.processingStatus = status;
        this.retryCount = retryCount;
        this.lastError = lastError;
        this.publishedAt = publishedAt;
    }

    public String getEventId() { return eventId; }
    public String getEventType() { return eventType; }
    public String getAggregateType() { return aggregateType; }
    public String getAggregateId() { return aggregateId; }
    public String getPayload() { return payload; }
    public Instant getCreatedAt() { return createdAt; }
    public OutboxStatus getProcessingStatus() { return processingStatus; }
    public int getRetryCount() { return retryCount; }
    public String getLastError() { return lastError; }
    public Instant getPublishedAt() { return publishedAt; }
    public long getVersion() { return version; }
}
