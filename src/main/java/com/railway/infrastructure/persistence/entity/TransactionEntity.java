package com.railway.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "transactions")
public class TransactionEntity {

    @Id
    @Column(name = "transaction_id", length = 64, nullable = false)
    private String transactionId;

    @Column(name = "booking_id", length = 64, nullable = false)
    private String bookingId;

    @Column(name = "payment_id", length = 64)
    private String paymentId;

    @Column(name = "refund_id", length = 64)
    private String refundId;

    @Column(name = "transaction_type", length = 32, nullable = false)
    private String transactionType;

    @Column(name = "amount_paise", nullable = false)
    private long amountPaise;

    @Column(name = "currency", length = 3, nullable = false)
    private String currency;

    @Column(name = "gateway_reference", length = 128)
    private String gatewayReference;

    @Column(name = "status", length = 24, nullable = false)
    private String status;

    @Column(name = "correlation_id", length = 64)
    private String correlationId;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    protected TransactionEntity() {
    }

    public TransactionEntity(String transactionId,
                             String bookingId,
                             String paymentId,
                             String refundId,
                             String transactionType,
                             long amountPaise,
                             String currency,
                             String gatewayReference,
                             String status,
                             String correlationId,
                             Instant occurredAt) {
        this.transactionId = transactionId;
        this.bookingId = bookingId;
        this.paymentId = paymentId;
        this.refundId = refundId;
        this.transactionType = transactionType;
        this.amountPaise = amountPaise;
        this.currency = currency;
        this.gatewayReference = gatewayReference;
        this.status = status;
        this.correlationId = correlationId;
        this.occurredAt = occurredAt != null ? occurredAt : Instant.now();
    }

    public String getTransactionId() { return transactionId; }
    public String getBookingId() { return bookingId; }
    public String getPaymentId() { return paymentId; }
    public String getRefundId() { return refundId; }
    public String getTransactionType() { return transactionType; }
    public long getAmountPaise() { return amountPaise; }
    public String getCurrency() { return currency; }
    public String getGatewayReference() { return gatewayReference; }
    public String getStatus() { return status; }
    public String getCorrelationId() { return correlationId; }
    public Instant getOccurredAt() { return occurredAt; }
}
