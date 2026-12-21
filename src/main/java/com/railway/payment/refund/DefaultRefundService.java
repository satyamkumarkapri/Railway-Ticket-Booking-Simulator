package com.railway.payment.refund;

import com.railway.domain.identifier.BookingId;
import com.railway.domain.valueobject.Money;
import com.railway.payment.domain.enums.PaymentStatus;
import com.railway.payment.domain.enums.RefundStatus;
import com.railway.payment.domain.model.Payment;
import com.railway.payment.domain.model.Refund;
import com.railway.payment.domain.valueobject.IdempotencyKey;
import com.railway.payment.domain.valueobject.PaymentId;
import com.railway.payment.domain.valueobject.RefundId;
import com.railway.payment.domain.valueobject.RefundRequest;
import com.railway.payment.domain.valueobject.TransactionReference;
import com.railway.payment.failure.BusinessFailure;
import com.railway.payment.failure.RailwayPaymentFailure;
import com.railway.payment.failure.Result;
import com.railway.payment.failure.TransientInfrastructureFailure;
import com.railway.payment.idempotency.IdempotencyStore;
import com.railway.payment.idempotency.RequestFingerprint;
import com.railway.payment.outbox.OutboxEventType;
import com.railway.payment.outbox.OutboxPublisher;
import com.railway.payment.payment.gateway.GatewayOutcome;
import com.railway.payment.payment.gateway.GatewayRefundRequest;
import com.railway.payment.payment.gateway.GatewayRefundResponse;
import com.railway.payment.payment.gateway.PaymentGateway;
import com.railway.payment.repository.PaymentRepository;
import com.railway.payment.repository.RefundRepository;
import com.railway.validation.Contract;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Default implementation of {@link RefundService} enforcing idempotency,
 * cumulative refund limits, cancellation charge rules, timeout safety, and outbox events.
 */
public class DefaultRefundService implements RefundService {

    private static final Logger log = LoggerFactory.getLogger(DefaultRefundService.class);

    private final PaymentRepository paymentRepository;
    private final RefundRepository refundRepository;
    private final PaymentGateway paymentGateway;
    private final IdempotencyStore idempotencyStore;
    private final OutboxPublisher outboxPublisher;
    private final CancellationChargePolicy chargePolicy;
    private final Clock clock;
    private final ConcurrentHashMap<String, ReentrantLock> paymentLocks = new ConcurrentHashMap<>();

    public DefaultRefundService(PaymentRepository paymentRepository,
                                RefundRepository refundRepository,
                                PaymentGateway paymentGateway,
                                IdempotencyStore idempotencyStore,
                                OutboxPublisher outboxPublisher,
                                CancellationChargePolicy chargePolicy,
                                Clock clock) {
        this.paymentRepository = Contract.requireNonNull(paymentRepository, "paymentRepository");
        this.refundRepository = Contract.requireNonNull(refundRepository, "refundRepository");
        this.paymentGateway = Contract.requireNonNull(paymentGateway, "paymentGateway");
        this.idempotencyStore = Contract.requireNonNull(idempotencyStore, "idempotencyStore");
        this.outboxPublisher = Contract.requireNonNull(outboxPublisher, "outboxPublisher");
        this.chargePolicy = Contract.requireNonNull(chargePolicy, "chargePolicy");
        this.clock = Contract.requireNonNull(clock, "clock");
    }

    @Override
    public Result<Refund, RailwayPaymentFailure> processRefund(RefundRequest request) {
        Contract.requireNonNull(request, "refundRequest");
        return executeRefund(request, false);
    }

    @Override
    public Result<Refund, RailwayPaymentFailure> reverseFailedPayment(PaymentId paymentId, String reason) {
        Contract.requireNonNull(paymentId, "paymentId");
        Optional<Payment> maybePayment = paymentRepository.findById(paymentId);
        if (maybePayment.isEmpty()) {
            return Result.failure(new BusinessFailure.PaymentNotFound("Payment not found: " + paymentId));
        }
        Payment payment = maybePayment.get();
        if (payment.getRemainingRefundableAmount().isZero()) {
            return Result.failure(new BusinessFailure.BookingNotEligibleForRefund(
                    "Payment " + paymentId + " has no remaining refundable amount"));
        }
        RefundRequest request = RefundRequest.builder()
                .paymentId(paymentId)
                .requestedAmount(payment.getRemainingRefundableAmount())
                .idempotencyKey(IdempotencyKey.of("REV-" + paymentId.value()))
                .partial(false)
                .hoursBeforeDeparture(48)
                .reason(reason == null || reason.isBlank() ? "Failed payment reversal" : reason)
                .build();
        return executeRefund(request, true);
    }

    private Result<Refund, RailwayPaymentFailure> executeRefund(RefundRequest request, boolean reversal) {
        ReentrantLock lock = paymentLocks.computeIfAbsent(request.paymentId().value(), k -> new ReentrantLock());
        lock.lock();
        try {
            String fingerprint = RequestFingerprint.ofRefundRequest(request);
            Instant now = clock.instant();

            IdempotencyStore.ReservationOutcome reservation =
                    idempotencyStore.reserve(request.idempotencyKey(), fingerprint, now);

            if (reservation instanceof IdempotencyStore.ReservationOutcome.Conflict conflict) {
                return Result.failure(new BusinessFailure.IdempotencyConflict(
                        "Refund idempotency key '" + request.idempotencyKey()
                                + "' was already used with a different request payload (existing="
                                + conflict.existing().resourceId() + ")"));
            }

            if (reservation instanceof IdempotencyStore.ReservationOutcome.ExistingMatch) {
                Optional<Refund> existing = refundRepository.findByIdempotencyKey(request.idempotencyKey());
                if (existing.isPresent()) {
                    log.info("Returning idempotent refund result {} for key={}",
                            existing.get().getRefundId(), request.idempotencyKey());
                    return Result.success(existing.get());
                }
                return Result.failure(new BusinessFailure.DuplicateOperation(
                        "Duplicate refund request in progress for key=" + request.idempotencyKey()));
            }

            Optional<Payment> maybePayment = paymentRepository.findById(request.paymentId());
            if (maybePayment.isEmpty()) {
                idempotencyStore.release(request.idempotencyKey());
                return Result.failure(new BusinessFailure.PaymentNotFound(
                        "Payment not found: " + request.paymentId()));
            }

            Payment payment = maybePayment.get();
            if (!payment.getStatus().isCaptured() || payment.getStatus() == PaymentStatus.REFUNDED) {
                idempotencyStore.release(request.idempotencyKey());
                return Result.failure(new BusinessFailure.BookingNotEligibleForRefund(
                        "Payment " + payment.getPaymentId() + " in state " + payment.getStatus()
                                + " is not eligible for refund"));
            }

            Money remaining = payment.getRemainingRefundableAmount();
            if (request.requestedAmount().compareTo(remaining) > 0) {
                idempotencyStore.release(request.idempotencyKey());
                return Result.failure(new BusinessFailure.RefundLimitExceeded(
                        "Requested refund " + request.requestedAmount()
                                + " exceeds remaining refundable amount " + remaining
                                + " (original=" + payment.getAmount()
                                + ", alreadyRefunded=" + payment.getRefundedAmount() + ")"));
            }

            Money cancellationCharge = chargePolicy.calculateCharge(
                    request.requestedAmount(), request.hoursBeforeDeparture(), reversal);
            Money netRefund = request.requestedAmount().minusNonNegative(cancellationCharge);

            Refund refund = new Refund(
                    RefundId.generate(),
                    payment.getPaymentId(),
                    payment.getBookingId(),
                    request.idempotencyKey(),
                    fingerprint,
                    request.requestedAmount(),
                    cancellationCharge,
                    netRefund,
                    request.partial(),
                    request.reason(),
                    now
            );

            payment.markRefundPending(now);
            paymentRepository.save(payment);
            refundRepository.save(refund);
            outboxPublisher.record(OutboxEventType.REFUND_REQUESTED, refund.getRefundId().value(),
                    "paymentId=" + payment.getPaymentId() + ",gross=" + refund.getGrossRequestedAmount()
                            + ",net=" + refund.getNetRefundAmount());

            // Non-refundable window (net == 0): complete locally without calling gateway.
            if (netRefund.isZero()) {
                refund.markProcessing(TransactionReference.of("NO-REFUND-FEE"), now);
                refund.markSuccess(TransactionReference.of("NO-REFUND-FEE"), now);
                payment.applyRefund(request.requestedAmount(), now);
                refundRepository.save(refund);
                paymentRepository.save(payment);
                idempotencyStore.markCompleted(request.idempotencyKey(), refund.getRefundId().value(), now);
                outboxPublisher.record(OutboxEventType.REFUND_COMPLETED, refund.getRefundId().value(),
                        "status=SUCCESS,net=0");
                return Result.success(refund);
            }

            refund.markProcessing(null, now);
            GatewayRefundResponse gwResp = paymentGateway.refund(new GatewayRefundRequest(
                    refund.getRefundId(),
                    payment.getPaymentId(),
                    payment.getTransactionReference(),
                    netRefund,
                    request.idempotencyKey(),
                    request.reason()
            ));

            Instant after = clock.instant();
            return switch (gwResp.outcome()) {
                case SUCCESS, DUPLICATE_REQUEST -> {
                    TransactionReference ref = gwResp.refundReference() != null
                            ? gwResp.refundReference()
                            : TransactionReference.generate("RFD");
                    refund.markSuccess(ref, after);
                    payment.applyRefund(request.requestedAmount(), after);
                    refundRepository.save(refund);
                    paymentRepository.save(payment);
                    idempotencyStore.markCompleted(request.idempotencyKey(), refund.getRefundId().value(), after);
                    outboxPublisher.record(OutboxEventType.REFUND_COMPLETED, refund.getRefundId().value(),
                            "paymentId=" + payment.getPaymentId() + ",net=" + netRefund + ",ref=" + ref);
                    log.info("Refund {} succeeded: gross={} charge={} net={}",
                            refund.getRefundId(), request.requestedAmount(), cancellationCharge, netRefund);
                    yield Result.success(refund);
                }
                case TIMEOUT -> {
                    refund.markUnknown(gwResp.message(), gwResp.refundReference(), after);
                    refundRepository.save(refund);
                    idempotencyStore.markCompleted(request.idempotencyKey(), refund.getRefundId().value(), after);
                    log.warn("Refund {} timed out; marked UNKNOWN pending reconciliation", refund.getRefundId());
                    yield Result.failure(new TransientInfrastructureFailure.GatewayTimeout(gwResp.message()));
                }
                case UNAVAILABLE -> {
                    refund.markFailed(gwResp.message(), gwResp.refundReference(), after);
                    payment.revertRefundPending(after);
                    refundRepository.save(refund);
                    paymentRepository.save(payment);
                    idempotencyStore.release(request.idempotencyKey());
                    yield Result.failure(new TransientInfrastructureFailure.GatewayUnavailable(gwResp.message()));
                }
                default -> {
                    refund.markFailed(gwResp.message(), gwResp.refundReference(), after);
                    payment.revertRefundPending(after);
                    refundRepository.save(refund);
                    paymentRepository.save(payment);
                    idempotencyStore.markCompleted(request.idempotencyKey(), refund.getRefundId().value(), after);
                    yield Result.failure(new BusinessFailure.PaymentRejected(gwResp.message()));
                }
            };
        } finally {
            lock.unlock();
        }
    }

    @Override
    public Result<Refund, RailwayPaymentFailure> reconcileRefund(RefundId refundId) {
        Contract.requireNonNull(refundId, "refundId");
        Optional<Refund> maybeRefund = refundRepository.findById(refundId);
        if (maybeRefund.isEmpty()) {
            return Result.failure(new BusinessFailure.PaymentNotFound("Refund not found: " + refundId));
        }
        Refund refund = maybeRefund.get();
        if (refund.getStatus() != RefundStatus.UNKNOWN) {
            return Result.success(refund);
        }
        Payment payment = paymentRepository.findById(refund.getPaymentId()).orElse(null);
        if (payment == null) {
            return Result.failure(new BusinessFailure.PaymentNotFound("Parent payment not found: " + refund.getPaymentId()));
        }
        Instant now = clock.instant();
        TransactionReference ref = refund.getTransactionReference() != null
                ? refund.getTransactionReference()
                : TransactionReference.generate("RFD-REC");
        refund.markSuccess(ref, now);
        payment.applyRefund(refund.getGrossRequestedAmount(), now);
        refundRepository.save(refund);
        paymentRepository.save(payment);
        outboxPublisher.record(OutboxEventType.REFUND_COMPLETED, refund.getRefundId().value(),
                "reconciled=true,paymentId=" + payment.getPaymentId());
        return Result.success(refund);
    }

    @Override
    public Optional<Refund> findRefundById(RefundId refundId) {
        return refundRepository.findById(refundId);
    }

    @Override
    public List<Refund> getRefundHistoryForPayment(PaymentId paymentId) {
        return refundRepository.findByPaymentId(paymentId);
    }

    @Override
    public List<Refund> getRefundHistoryForBooking(BookingId bookingId) {
        return refundRepository.findByBookingId(bookingId);
    }

    @Override
    public List<Refund> getAllRefunds() {
        return refundRepository.findAll();
    }
}
