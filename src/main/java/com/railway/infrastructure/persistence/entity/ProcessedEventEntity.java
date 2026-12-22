package com.railway.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "processed_events")
public class ProcessedEventEntity {

    @EmbeddedId
    private ProcessedEventId id;

    @Column(name = "processed_at", nullable = false)
    private Instant processedAt;

    protected ProcessedEventEntity() {
    }

    public ProcessedEventEntity(String eventId, String consumerName, Instant processedAt) {
        this.id = new ProcessedEventId(eventId, consumerName);
        this.processedAt = processedAt != null ? processedAt : Instant.now();
    }

    public ProcessedEventId getId() { return id; }
    public Instant getProcessedAt() { return processedAt; }

    @Embeddable
    public static class ProcessedEventId implements Serializable {
        private static final long serialVersionUID = 1L;

        @Column(name = "event_id", length = 64, nullable = false)
        private String eventId;

        @Column(name = "consumer_name", length = 80, nullable = false)
        private String consumerName;

        protected ProcessedEventId() {
        }

        public ProcessedEventId(String eventId, String consumerName) {
            this.eventId = eventId;
            this.consumerName = consumerName;
        }

        public String getEventId() { return eventId; }
        public String getConsumerName() { return consumerName; }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof ProcessedEventId that)) return false;
            return Objects.equals(eventId, that.eventId) && Objects.equals(consumerName, that.consumerName);
        }

        @Override
        public int hashCode() {
            return Objects.hash(eventId, consumerName);
        }
    }
}
