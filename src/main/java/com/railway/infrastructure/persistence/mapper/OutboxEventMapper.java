package com.railway.infrastructure.persistence.mapper;

import com.railway.infrastructure.persistence.entity.OutboxEventEntity;
import com.railway.payment.domain.enums.OutboxStatus;
import com.railway.payment.outbox.OutboxEvent;
import com.railway.payment.outbox.OutboxEventType;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class OutboxEventMapper {

    public OutboxEvent toDomain(OutboxEventEntity entity) {
        return new OutboxEvent(
                entity.getEventId(),
                OutboxEventType.valueOf(entity.getEventType()),
                entity.getAggregateId(),
                entity.getPayload(),
                entity.getCreatedAt(),
                entity.getProcessingStatus(),
                entity.getRetryCount(),
                entity.getLastError()
        );
    }

    public OutboxEventEntity toNewEntity(OutboxEvent event, String aggregateType) {
        Instant publishedAt = event.processingStatus() == OutboxStatus.PUBLISHED ? Instant.now() : null;
        return new OutboxEventEntity(
                event.eventId(),
                event.eventType().name(),
                aggregateType != null ? aggregateType : inferAggregateType(event.eventType()),
                event.aggregateId(),
                event.payload(),
                event.createdAt(),
                event.processingStatus(),
                event.retryCount(),
                event.lastError(),
                publishedAt
        );
    }

    public String inferAggregateType(OutboxEventType eventType) {
        return switch (eventType) {
            case BOOKING_CREATED, SEAT_ALLOCATED, BOOKING_CANCELLED,
                    BOOKING_PAYMENT_CONFIRMED, BOOKING_COMPENSATION_TRIGGERED -> "BOOKING";
            case PAYMENT_INITIATED, PAYMENT_SUCCEEDED, PAYMENT_FAILED, PAYMENT_UNKNOWN -> "PAYMENT";
            case REFUND_REQUESTED, REFUND_COMPLETED -> "REFUND";
        };
    }
}
