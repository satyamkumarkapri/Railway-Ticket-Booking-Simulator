package com.railway.payment.domain.model;

import com.railway.domain.identifier.BookingId;
import com.railway.domain.valueobject.Money;
import com.railway.payment.domain.enums.RefundStatus;
import com.railway.payment.domain.valueobject.IdempotencyKey;
import com.railway.payment.domain.valueobject.PaymentId;
import com.railway.payment.domain.valueobject.RefundId;
import com.railway.payment.domain.valueobject.TransactionReference;
import com.railway.payment.failure.PaymentContractException;
import com.railway.payment.failure.ProgrammerError;
import com.railway.validation.Contract;

import java.time.Instant;
import java.util.Objects;

/**
 * Domain entity representing a full or partial refund against a captured {@link Payment}.
 */
public class Refund {

    private final RefundId refundId;
    private final PaymentId paymentId;
    private final BookingId bookingId;
    private final IdempotencyKey idempotencyKey;
    private final String requestFingerprint;
    private final Money grossRequestedAmount;
    private final Money cancellationCharge;
    private final Money netRefundAmount;
    private final boolean partial;
    private final String reason;
    private final Instant createdAt;

    private TransactionReference transactionReference;
    private RefundStatus status;
    private String failureReason;
    private Instant updatedAt;

    public Refund(RefundId refundId,
                  PaymentId paymentId,
                  BookingId bookingId,
                  IdempotencyKey idempotencyKey,
                  String requestFingerprint,
                  Money grossRequestedAmount,
                  Money cancellationCharge,
                  Money netRefundAmount,
                  boolean partial,
                  String reason,
                  Instant now) {
        this.refundId = Contract.requireNonNull(refundId, "refundId");
        this.paymentId = Contract.requireNonNull(paymentId, "paymentId");
        this.bookingId = Contract.requireNonNull(bookingId, "bookingId");
        this.idempotencyKey = Contract.requireNonNull(idempotencyKey, "idempotencyKey");
        this.requestFingerprint = Contract.requireNonBlank(requestFingerprint, "requestFingerprint");
        this.grossRequestedAmount = Contract.requireNonNull(grossRequestedAmount, "grossRequestedAmount")
                .requireNonNegative("Gross refund amount");
        this.cancellationCharge = Contract.requireNonNull(cancellationCharge, "cancellationCharge")
                .requireNonNegative("Cancellation charge");
        this.netRefundAmount = Contract.requireNonNull(netRefundAmount, "netRefundAmount")
                .requireNonNegative("Net refund amount");
        Contract.require(cancellationCharge.plus(netRefundAmount).equals(grossRequestedAmount),
                "cancellationCharge + netRefundAmount must equal grossRequestedAmount");
        this.partial = partial;
        this.reason = Contract.requireNonBlank(reason, "reason");
        this.createdAt = Contract.requireNonNull(now, "createdAt");
        this.updatedAt = now;
        this.status = RefundStatus.REQUESTED;
    }

    /**
     * Rehydrates a persisted {@link Refund} entity from durable storage.
     */
    public static Refund rehydrate(RefundId refundId,
                                   PaymentId paymentId,
                                   BookingId bookingId,
                                   IdempotencyKey idempotencyKey,
                                   String requestFingerprint,
                                   Money grossRequestedAmount,
                                   Money cancellationCharge,
                                   Money netRefundAmount,
                                   boolean partial,
                                   String reason,
                                   TransactionReference transactionReference,
                                   RefundStatus status,
                                   String failureReason,
                                   Instant createdAt,
                                   Instant updatedAt) {
        Refund refund = new Refund(
                refundId,
                paymentId,
                bookingId,
                idempotencyKey,
                requestFingerprint,
                grossRequestedAmount,
                cancellationCharge,
                netRefundAmount,
                partial,
                reason,
                createdAt
        );
        refund.transactionReference = transactionReference;
        refund.status = Contract.requireNonNull(status, "status");
        refund.failureReason = failureReason;
        refund.updatedAt = Contract.requireNonNull(updatedAt, "updatedAt");
        return refund;
    }

    public void markProcessing(TransactionReference reference, Instant now) {
        transitionTo(RefundStatus.PROCESSING, now);
        if (reference != null) {
            this.transactionReference = reference;
        }
    }

    public void markSuccess(TransactionReference reference, Instant now) {
        transitionTo(RefundStatus.SUCCESS, now);
        this.transactionReference = Contract.requireNonNull(reference, "transactionReference");
        this.failureReason = null;
    }

    public void markFailed(String reason, TransactionReference reference, Instant now) {
        transitionTo(RefundStatus.FAILED, now);
        if (reference != null) {
            this.transactionReference = reference;
        }
        this.failureReason = (reason == null || reason.isBlank()) ? "Refund failed" : reason.trim();
    }

    public void markUnknown(String reason, TransactionReference reference, Instant now) {
        transitionTo(RefundStatus.UNKNOWN, now);
        if (reference != null) {
            this.transactionReference = reference;
        }
        this.failureReason = (reason == null || reason.isBlank()) ? "Refund outcome unknown" : reason.trim();
    }

    private void transitionTo(RefundStatus target, Instant now) {
        Contract.requireNonNull(now, "updatedAt");
        if (!status.canTransitionTo(target)) {
            throw new PaymentContractException(new ProgrammerError.InvalidStateTransition(
                    "Refund " + refundId + " cannot transition from " + status + " to " + target));
        }
        this.status = target;
        this.updatedAt = now;
    }

    public RefundId getRefundId() {
        return refundId;
    }

    public PaymentId getPaymentId() {
        return paymentId;
    }

    public BookingId getBookingId() {
        return bookingId;
    }

    public IdempotencyKey getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getRequestFingerprint() {
        return requestFingerprint;
    }

    public Money getGrossRequestedAmount() {
        return grossRequestedAmount;
    }

    public Money getCancellationCharge() {
        return cancellationCharge;
    }

    public Money getNetRefundAmount() {
        return netRefundAmount;
    }

    public boolean isPartial() {
        return partial;
    }

    public String getReason() {
        return reason;
    }

    public TransactionReference getTransactionReference() {
        return transactionReference;
    }

    public RefundStatus getStatus() {
        return status;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Refund refund)) {
            return false;
        }
        return refundId.equals(refund.refundId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(refundId);
    }

    @Override
    public String toString() {
        return "Refund{" + refundId + ", payment=" + paymentId + ", gross=" + grossRequestedAmount
                + ", charge=" + cancellationCharge + ", net=" + netRefundAmount + ", status=" + status + "}";
    }
}
