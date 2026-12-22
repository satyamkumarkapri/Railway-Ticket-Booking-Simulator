package com.railway.payment.domain.model;

import com.railway.domain.identifier.BookingId;
import com.railway.domain.valueobject.Money;
import com.railway.payment.domain.enums.PaymentMethod;
import com.railway.payment.domain.enums.PaymentStatus;
import com.railway.payment.domain.valueobject.IdempotencyKey;
import com.railway.payment.domain.valueobject.PaymentId;
import com.railway.payment.domain.valueobject.TransactionReference;
import com.railway.payment.failure.PaymentContractException;
import com.railway.payment.failure.ProgrammerError;
import com.railway.validation.Contract;

import java.time.Instant;
import java.util.Objects;

/**
 * Aggregate Root representing a railway ticket payment transaction.
 * Reuses Part 1's {@link BookingId} and immutable {@link Money} ({@code long} paise).
 */
public class Payment {

    private final PaymentId paymentId;
    private final BookingId bookingId;
    private final Money amount;
    private final PaymentMethod paymentMethod;
    private final String maskedInstrument;
    private final IdempotencyKey idempotencyKey;
    private final String requestFingerprint;
    private final Instant createdAt;

    private TransactionReference transactionReference;
    private PaymentStatus status;
    private Money refundedAmount;
    private String failureReason;
    private int attemptCount;
    private Instant updatedAt;

    private Payment(PaymentId paymentId,
                    BookingId bookingId,
                    Money amount,
                    PaymentMethod paymentMethod,
                    String maskedInstrument,
                    IdempotencyKey idempotencyKey,
                    String requestFingerprint,
                    Instant now) {
        this.paymentId = Contract.requireNonNull(paymentId, "paymentId");
        this.bookingId = Contract.requireNonNull(bookingId, "bookingId");
        this.amount = Contract.requireNonNull(amount, "amount");
        Contract.require(amount.isPositive(), "Payment amount must be strictly positive");
        this.paymentMethod = Contract.requireNonNull(paymentMethod, "paymentMethod");
        this.maskedInstrument = Contract.requireNonBlank(maskedInstrument, "maskedInstrument");
        this.idempotencyKey = Contract.requireNonNull(idempotencyKey, "idempotencyKey");
        this.requestFingerprint = Contract.requireNonBlank(requestFingerprint, "requestFingerprint");
        this.createdAt = Contract.requireNonNull(now, "createdAt");
        this.updatedAt = now;
        this.status = PaymentStatus.INITIATED;
        this.refundedAmount = Money.zero(amount.getCurrency());
        this.attemptCount = 0;
        checkInvariants();
    }

    public static Payment initiate(BookingId bookingId,
                                   Money amount,
                                   PaymentMethod paymentMethod,
                                   String maskedInstrument,
                                   IdempotencyKey idempotencyKey,
                                   String requestFingerprint,
                                   Instant now) {
        return new Payment(
                PaymentId.generate(),
                bookingId,
                amount,
                paymentMethod,
                maskedInstrument,
                idempotencyKey,
                requestFingerprint,
                now
        );
    }

    /**
     * Rehydrates a persisted {@link Payment} aggregate from durable storage.
     */
    public static Payment rehydrate(PaymentId paymentId,
                                    BookingId bookingId,
                                    Money amount,
                                    PaymentMethod paymentMethod,
                                    String maskedInstrument,
                                    IdempotencyKey idempotencyKey,
                                    String requestFingerprint,
                                    TransactionReference transactionReference,
                                    PaymentStatus status,
                                    Money refundedAmount,
                                    String failureReason,
                                    int attemptCount,
                                    Instant createdAt,
                                    Instant updatedAt) {
        Payment payment = new Payment(
                paymentId,
                bookingId,
                amount,
                paymentMethod,
                maskedInstrument,
                idempotencyKey,
                requestFingerprint,
                createdAt
        );
        payment.transactionReference = transactionReference;
        payment.status = Contract.requireNonNull(status, "status");
        payment.refundedAmount = Contract.requireNonNull(refundedAmount, "refundedAmount");
        payment.failureReason = failureReason;
        Contract.require(attemptCount >= 0, "attemptCount cannot be negative");
        payment.attemptCount = attemptCount;
        payment.updatedAt = Contract.requireNonNull(updatedAt, "updatedAt");
        payment.checkInvariants();
        return payment;
    }

    public void markProcessing(TransactionReference reference, Instant now) {
        transitionTo(PaymentStatus.PROCESSING, now);
        if (reference != null) {
            this.transactionReference = reference;
        }
        this.attemptCount++;
        checkInvariants();
    }

    public void markSuccess(TransactionReference reference, Instant now) {
        transitionTo(PaymentStatus.SUCCESS, now);
        this.transactionReference = Contract.requireNonNull(reference, "transactionReference");
        this.failureReason = null;
        checkInvariants();
    }

    public void markFailed(String reason, TransactionReference reference, Instant now) {
        transitionTo(PaymentStatus.FAILED, now);
        if (reference != null) {
            this.transactionReference = reference;
        }
        this.failureReason = (reason == null || reason.isBlank()) ? "Payment failed" : reason.trim();
        checkInvariants();
    }

    public void markUnknown(String reason, TransactionReference reference, Instant now) {
        transitionTo(PaymentStatus.UNKNOWN, now);
        if (reference != null) {
            this.transactionReference = reference;
        }
        this.failureReason = (reason == null || reason.isBlank()) ? "Outcome unknown pending reconciliation" : reason.trim();
        checkInvariants();
    }

    public void markRefundPending(Instant now) {
        transitionTo(PaymentStatus.REFUND_PENDING, now);
        checkInvariants();
    }

    public void applyRefund(Money grossRefundAmount, Instant now) {
        Contract.requireNonNull(grossRefundAmount, "grossRefundAmount");
        Contract.require(grossRefundAmount.isPositive(), "Refund amount must be positive");
        Money newRefunded = this.refundedAmount.plus(grossRefundAmount);
        if (newRefunded.compareTo(this.amount) > 0) {
            throw new PaymentContractException(new ProgrammerError.InvariantViolation(
                    "Cumulative refund " + newRefunded + " exceeds captured payment amount " + this.amount));
        }
        this.refundedAmount = newRefunded;
        if (this.refundedAmount.equals(this.amount)) {
            if (this.status != PaymentStatus.REFUNDED) {
                transitionTo(PaymentStatus.REFUNDED, now);
            }
        } else if (this.status == PaymentStatus.REFUND_PENDING) {
            transitionTo(PaymentStatus.SUCCESS, now);
        } else {
            this.updatedAt = Contract.requireNonNull(now, "updatedAt");
        }
        checkInvariants();
    }

    public void revertRefundPending(Instant now) {
        if (this.status == PaymentStatus.REFUND_PENDING) {
            transitionTo(PaymentStatus.SUCCESS, now);
        }
        checkInvariants();
    }

    public Money getRemainingRefundableAmount() {
        return amount.minusNonNegative(refundedAmount);
    }

    private void transitionTo(PaymentStatus target, Instant now) {
        Contract.requireNonNull(now, "updatedAt");
        if (!status.canTransitionTo(target)) {
            throw new PaymentContractException(new ProgrammerError.InvalidStateTransition(
                    "Payment " + paymentId + " cannot transition from " + status + " to " + target));
        }
        this.status = target;
        this.updatedAt = now;
    }

    private void checkInvariants() {
        if (refundedAmount.isNegative() || refundedAmount.compareTo(amount) > 0) {
            throw new PaymentContractException(new ProgrammerError.InvariantViolation(
                    "refundedAmount out of range: " + refundedAmount + " / " + amount));
        }
    }

    public PaymentId getPaymentId() {
        return paymentId;
    }

    public BookingId getBookingId() {
        return bookingId;
    }

    public Money getAmount() {
        return amount;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public String getMaskedInstrument() {
        return maskedInstrument;
    }

    public IdempotencyKey getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getRequestFingerprint() {
        return requestFingerprint;
    }

    public TransactionReference getTransactionReference() {
        return transactionReference;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public Money getRefundedAmount() {
        return refundedAmount;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public int getAttemptCount() {
        return attemptCount;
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
        if (!(o instanceof Payment payment)) {
            return false;
        }
        return paymentId.equals(payment.paymentId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(paymentId);
    }

    @Override
    public String toString() {
        return "Payment{" + paymentId + ", booking=" + bookingId + ", amount=" + amount
                + ", method=" + paymentMethod + ", status=" + status + "}";
    }
}
