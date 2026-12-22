package com.railway.infrastructure.persistence.entity;

import com.railway.payment.domain.enums.RefundStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;

@Entity
@Table(name = "refunds")
public class RefundEntity {

    @Id
    @Column(name = "refund_id", length = 64, nullable = false)
    private String refundId;

    @Column(name = "payment_id", length = 64, nullable = false)
    private String paymentId;

    @Column(name = "booking_id", length = 64, nullable = false)
    private String bookingId;

    @Column(name = "idempotency_key", length = 128, nullable = false, unique = true)
    private String idempotencyKey;

    @Column(name = "request_fingerprint", length = 128, nullable = false)
    private String requestFingerprint;

    @Column(name = "gross_requested_paise", nullable = false)
    private long grossRequestedPaise;

    @Column(name = "cancellation_charge_paise", nullable = false)
    private long cancellationChargePaise;

    @Column(name = "net_refund_paise", nullable = false)
    private long netRefundPaise;

    @Column(name = "currency", length = 3, nullable = false)
    private String currency;

    @Column(name = "is_partial", nullable = false)
    private boolean partial;

    @Column(name = "reason", length = 500, nullable = false)
    private String reason;

    @Column(name = "transaction_reference", length = 128)
    private String transactionReference;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 24, nullable = false)
    private RefundStatus status;

    @Column(name = "failure_reason", length = 500)
    private String failureReason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected RefundEntity() {
    }

    public RefundEntity(String refundId,
                        String paymentId,
                        String bookingId,
                        String idempotencyKey,
                        String requestFingerprint,
                        long grossRequestedPaise,
                        long cancellationChargePaise,
                        long netRefundPaise,
                        String currency,
                        boolean partial,
                        String reason,
                        String transactionReference,
                        RefundStatus status,
                        String failureReason,
                        Instant createdAt,
                        Instant updatedAt) {
        this.refundId = refundId;
        this.paymentId = paymentId;
        this.bookingId = bookingId;
        this.idempotencyKey = idempotencyKey;
        this.requestFingerprint = requestFingerprint;
        this.grossRequestedPaise = grossRequestedPaise;
        this.cancellationChargePaise = cancellationChargePaise;
        this.netRefundPaise = netRefundPaise;
        this.currency = currency;
        this.partial = partial;
        this.reason = reason;
        this.transactionReference = transactionReference;
        this.status = status;
        this.failureReason = failureReason;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public void updateState(String transactionReference, RefundStatus status, String failureReason, Instant updatedAt) {
        this.transactionReference = transactionReference;
        this.status = status;
        this.failureReason = failureReason;
        this.updatedAt = updatedAt;
    }

    public String getRefundId() { return refundId; }
    public String getPaymentId() { return paymentId; }
    public String getBookingId() { return bookingId; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getRequestFingerprint() { return requestFingerprint; }
    public long getGrossRequestedPaise() { return grossRequestedPaise; }
    public long getCancellationChargePaise() { return cancellationChargePaise; }
    public long getNetRefundPaise() { return netRefundPaise; }
    public String getCurrency() { return currency; }
    public boolean isPartial() { return partial; }
    public String getReason() { return reason; }
    public String getTransactionReference() { return transactionReference; }
    public RefundStatus getStatus() { return status; }
    public String getFailureReason() { return failureReason; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public long getVersion() { return version; }
}
