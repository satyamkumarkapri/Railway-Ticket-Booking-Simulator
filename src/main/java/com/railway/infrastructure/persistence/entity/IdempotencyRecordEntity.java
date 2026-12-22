package com.railway.infrastructure.persistence.entity;

import com.railway.payment.idempotency.IdempotencyRecord;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;

@Entity
@Table(name = "idempotency_records")
public class IdempotencyRecordEntity {

    @Id
    @Column(name = "idempotency_key", length = 128, nullable = false)
    private String idempotencyKey;

    @Column(name = "scope", length = 32, nullable = false)
    private String scope;

    @Column(name = "request_fingerprint", length = 128, nullable = false)
    private String requestFingerprint;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 24, nullable = false)
    private IdempotencyRecord.Status status;

    @Column(name = "resource_id", length = 64)
    private String resourceId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected IdempotencyRecordEntity() {
    }

    public IdempotencyRecordEntity(String idempotencyKey,
                                   String scope,
                                   String requestFingerprint,
                                   IdempotencyRecord.Status status,
                                   String resourceId,
                                   Instant createdAt,
                                   Instant updatedAt) {
        this.idempotencyKey = idempotencyKey;
        this.scope = scope;
        this.requestFingerprint = requestFingerprint;
        this.status = status;
        this.resourceId = resourceId;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public void markCompleted(String resourceId, Instant updatedAt) {
        this.status = IdempotencyRecord.Status.COMPLETED;
        this.resourceId = resourceId;
        this.updatedAt = updatedAt;
    }

    public String getIdempotencyKey() { return idempotencyKey; }
    public String getScope() { return scope; }
    public String getRequestFingerprint() { return requestFingerprint; }
    public IdempotencyRecord.Status getStatus() { return status; }
    public String getResourceId() { return resourceId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public long getVersion() { return version; }
}
