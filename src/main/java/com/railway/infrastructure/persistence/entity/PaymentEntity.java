package com.railway.infrastructure.persistence.entity;

import com.railway.payment.domain.enums.PaymentMethod;
import com.railway.payment.domain.enums.PaymentStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;

@Entity
@Table(name = "payments")
public class PaymentEntity {

    @Id
    @Column(name = "payment_id", length = 64, nullable = false)
    private String paymentId;

    @Column(name = "booking_id", length = 64, nullable = false)
    private String bookingId;

    @Column(name = "amount_paise", nullable = false)
    private long amountPaise;

    @Column(name = "refunded_amount_paise", nullable = false)
    private long refundedAmountPaise;

    @Column(name = "currency", length = 3, nullable = false)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", length = 24, nullable = false)
    private PaymentMethod paymentMethod;

    @Column(name = "masked_instrument", length = 120, nullable = false)
    private String maskedInstrument;

    @Column(name = "idempotency_key", length = 128, nullable = false, unique = true)
    private String idempotencyKey;

    @Column(name = "request_fingerprint", length = 128, nullable = false)
    private String requestFingerprint;

    @Column(name = "transaction_reference", length = 128, unique = true)
    private String transactionReference;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 24, nullable = false)
    private PaymentStatus status;

    @Column(name = "failure_reason", length = 500)
    private String failureReason;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected PaymentEntity() {
    }

    public PaymentEntity(String paymentId,
                         String bookingId,
                         long amountPaise,
                         long refundedAmountPaise,
                         String currency,
                         PaymentMethod paymentMethod,
                         String maskedInstrument,
                         String idempotencyKey,
                         String requestFingerprint,
                         String transactionReference,
                         PaymentStatus status,
                         String failureReason,
                         int attemptCount,
                         Instant createdAt,
                         Instant updatedAt) {
        this.paymentId = paymentId;
        this.bookingId = bookingId;
        this.amountPaise = amountPaise;
        this.refundedAmountPaise = refundedAmountPaise;
        this.currency = currency;
        this.paymentMethod = paymentMethod;
        this.maskedInstrument = maskedInstrument;
        this.idempotencyKey = idempotencyKey;
        this.requestFingerprint = requestFingerprint;
        this.transactionReference = transactionReference;
        this.status = status;
        this.failureReason = failureReason;
        this.attemptCount = attemptCount;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public void updateState(long refundedAmountPaise,
                            String transactionReference,
                            PaymentStatus status,
                            String failureReason,
                            int attemptCount,
                            Instant updatedAt) {
        this.refundedAmountPaise = refundedAmountPaise;
        this.transactionReference = transactionReference;
        this.status = status;
        this.failureReason = failureReason;
        this.attemptCount = attemptCount;
        this.updatedAt = updatedAt;
    }

    public String getPaymentId() { return paymentId; }
    public String getBookingId() { return bookingId; }
    public long getAmountPaise() { return amountPaise; }
    public long getRefundedAmountPaise() { return refundedAmountPaise; }
    public String getCurrency() { return currency; }
    public PaymentMethod getPaymentMethod() { return paymentMethod; }
    public String getMaskedInstrument() { return maskedInstrument; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getRequestFingerprint() { return requestFingerprint; }
    public String getTransactionReference() { return transactionReference; }
    public PaymentStatus getStatus() { return status; }
    public String getFailureReason() { return failureReason; }
    public int getAttemptCount() { return attemptCount; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public long getVersion() { return version; }
}
