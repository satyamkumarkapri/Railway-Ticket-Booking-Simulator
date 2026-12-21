package com.railway.payment.payment.service;

import com.railway.domain.identifier.BookingId;
import com.railway.payment.domain.enums.PaymentStatus;
import com.railway.payment.domain.model.Payment;
import com.railway.payment.domain.model.Refund;
import com.railway.payment.domain.valueobject.PaymentId;
import com.railway.payment.domain.valueobject.PaymentRequest;
import com.railway.payment.domain.valueobject.PaymentResult;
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
import com.railway.payment.payment.gateway.GatewayChargeResponse;
import com.railway.payment.payment.gateway.GatewayOutcome;
import com.railway.payment.payment.gateway.PaymentGateway;
import com.railway.payment.payment.processor.PaymentMethodFactory;
import com.railway.payment.payment.processor.PaymentProcessor;
import com.railway.payment.refund.RefundService;
import com.railway.payment.repository.PaymentRepository;
import com.railway.payment.retry.RetryExecutor;
import com.railway.validation.Contract;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Core Payment Processing Service integrating:
 * <ul>
 *     <li>Atomic idempotency reservation + SHA-256 request fingerprinting + per-key concurrency locking</li>
 *     <li>{@link PaymentMethodFactory} strategy selection &amp; descriptor masking</li>
 *     <li>{@link RetryExecutor} retrying ONLY safe transient failures (never UNKNOWN timeouts!)</li>
 *     <li>{@link PaymentGateway} (typically wrapped in {@code ResilientPaymentGatewayProxy})</li>
 *     <li>{@link OutboxPublisher} event recording</li>
 *     <li>{@link PaymentEventListener} observer notifications</li>
 *     <li>{@link RefundService} delegation for refund processing</li>
 * </ul>
 */
public class DefaultPaymentService implements PaymentService {

    private static final Logger log = LoggerFactory.getLogger(DefaultPaymentService.class);

    private final PaymentRepository paymentRepository;
    private final PaymentGateway paymentGateway;
    private final PaymentMethodFactory processorFactory;
    private final IdempotencyStore idempotencyStore;
    private final RetryExecutor retryExecutor;
    private final OutboxPublisher outboxPublisher;
    private final RefundService refundService;
    private final Clock clock;
    private final ConcurrentHashMap<String, ReentrantLock> idempotencyLocks = new ConcurrentHashMap<>();
    private final List<PaymentEventListener> listeners = new CopyOnWriteArrayList<>();

    public DefaultPaymentService(PaymentRepository paymentRepository,
                                 PaymentGateway paymentGateway,
                                 PaymentMethodFactory processorFactory,
                                 IdempotencyStore idempotencyStore,
                                 RetryExecutor retryExecutor,
                                 OutboxPublisher outboxPublisher,
                                 RefundService refundService,
                                 Clock clock) {
        this.paymentRepository = Contract.requireNonNull(paymentRepository, "paymentRepository");
        this.paymentGateway = Contract.requireNonNull(paymentGateway, "paymentGateway");
        this.processorFactory = Contract.requireNonNull(processorFactory, "processorFactory");
        this.idempotencyStore = Contract.requireNonNull(idempotencyStore, "idempotencyStore");
        this.retryExecutor = Contract.requireNonNull(retryExecutor, "retryExecutor");
        this.outboxPublisher = Contract.requireNonNull(outboxPublisher, "outboxPublisher");
        this.refundService = Contract.requireNonNull(refundService, "refundService");
        this.clock = Contract.requireNonNull(clock, "clock");
    }

    public void addListener(PaymentEventListener listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    @Override
    public Result<PaymentResult, RailwayPaymentFailure> initiatePayment(PaymentRequest request) {
        Contract.requireNonNull(request, "paymentRequest");

        ReentrantLock lock = idempotencyLocks.computeIfAbsent(
                request.idempotencyKey().value(), k -> new ReentrantLock());
        lock.lock();
        try {
            String fingerprint = RequestFingerprint.ofPaymentRequest(request);
            Instant now = clock.instant();

            IdempotencyStore.ReservationOutcome reservation =
                    idempotencyStore.reserve(request.idempotencyKey(), fingerprint, now);

            if (reservation instanceof IdempotencyStore.ReservationOutcome.Conflict conflict) {
                log.warn("Idempotency conflict detected for key={} (existingResource={})",
                        request.idempotencyKey(), conflict.existing().resourceId());
                return Result.failure(new BusinessFailure.IdempotencyConflict(
                        "Idempotency key '" + request.idempotencyKey()
                                + "' was already used with a different payment request"));
            }

            if (reservation instanceof IdempotencyStore.ReservationOutcome.ExistingMatch) {
                Optional<Payment> existing = paymentRepository.findByIdempotencyKey(request.idempotencyKey());
                if (existing.isPresent()) {
                    Payment cached = existing.get();
                    log.info("Idempotent replay for key={} returning payment={} status={}",
                            request.idempotencyKey(), cached.getPaymentId(), cached.getStatus());
                    if (cached.getStatus() == PaymentStatus.UNKNOWN) {
                        return Result.failure(new TransientInfrastructureFailure.GatewayTimeout(
                                "Payment " + cached.getPaymentId()
                                        + " is UNKNOWN pending reconciliation; refusing duplicate charge"));
                    }
                    return Result.success(new PaymentResult(
                            cached, PaymentResult.formatReceipt(cached, true), true));
                }
                return Result.failure(new BusinessFailure.DuplicateOperation(
                        "A payment with idempotency key '" + request.idempotencyKey() + "' is already in progress"));
            }

            // Validate & mask payment instrument using PaymentMethodFactory
            PaymentProcessor processor = processorFactory.createProcessor(request.paymentMethod());
            Result<String, BusinessFailure> maskedResult = processor.validateAndMask(request);
            if (maskedResult instanceof Result.Failure<String, BusinessFailure> invalid) {
                idempotencyStore.release(request.idempotencyKey());
                return Result.failure(invalid.error());
            }
            String maskedInstrument = ((Result.Success<String, BusinessFailure>) maskedResult).value();

            // Persist INITIATED payment and emit PaymentInitiated outbox event
            Payment payment = Payment.initiate(
                    request.bookingId(),
                    request.amount(),
                    request.paymentMethod(),
                    maskedInstrument,
                    request.idempotencyKey(),
                    fingerprint,
                    now
            );
            paymentRepository.save(payment);
            outboxPublisher.record(OutboxEventType.PAYMENT_INITIATED, payment.getPaymentId().value(),
                    "bookingId=" + payment.getBookingId() + ",amount=" + payment.getAmount()
                            + ",method=" + payment.getPaymentMethod());
            notifyListeners(payment, "PAYMENT_INITIATED");

            payment.markProcessing(null, now);
            paymentRepository.save(payment);

            // Execute gateway charge with RetryPolicy (retries ONLY safe non-unknown transient failures)
            Result<GatewayChargeResponse, RailwayPaymentFailure> gwCall = retryExecutor.execute(
                    "charge:" + payment.getPaymentId(),
                    () -> {
                        GatewayChargeResponse resp = processor.process(payment, paymentGateway);
                        return classifyGatewayCharge(resp);
                    }
            );

            Instant after = clock.instant();
            if (gwCall instanceof Result.Success<GatewayChargeResponse, RailwayPaymentFailure> success) {
                GatewayChargeResponse resp = success.value();
                TransactionReference ref = resp.transactionReference() != null
                        ? resp.transactionReference()
                        : TransactionReference.generate("GW");
                payment.markSuccess(ref, after);
                paymentRepository.save(payment);
                idempotencyStore.markCompleted(request.idempotencyKey(), payment.getPaymentId().value(), after);
                outboxPublisher.record(OutboxEventType.PAYMENT_SUCCEEDED, payment.getPaymentId().value(),
                        "bookingId=" + payment.getBookingId() + ",amount=" + payment.getAmount() + ",ref=" + ref);
                notifyListeners(payment, "PAYMENT_SUCCEEDED");
                return Result.success(new PaymentResult(
                        payment, PaymentResult.formatReceipt(payment, false), false));
            }

            RailwayPaymentFailure failure = ((Result.Failure<GatewayChargeResponse, RailwayPaymentFailure>) gwCall).error();
            if (failure.isOutcomeUnknown()) {
                // Critical rule: Timeout MUST NOT automatically mark payment FAILED!
                payment.markUnknown(failure.message(), null, after);
                paymentRepository.save(payment);
                idempotencyStore.markCompleted(request.idempotencyKey(), payment.getPaymentId().value(), after);
                outboxPublisher.record(OutboxEventType.PAYMENT_UNKNOWN, payment.getPaymentId().value(),
                        "bookingId=" + payment.getBookingId() + ",reason=" + failure.message());
                notifyListeners(payment, "PAYMENT_UNKNOWN");
                return Result.failure(failure);
            }

            payment.markFailed(failure.message(), null, after);
            paymentRepository.save(payment);
            idempotencyStore.markCompleted(request.idempotencyKey(), payment.getPaymentId().value(), after);
            outboxPublisher.record(OutboxEventType.PAYMENT_FAILED, payment.getPaymentId().value(),
                    "bookingId=" + payment.getBookingId() + ",code=" + failure.code());
            notifyListeners(payment, "PAYMENT_FAILED");
            return Result.failure(failure);
        } finally {
            lock.unlock();
        }
    }

    private Result<GatewayChargeResponse, RailwayPaymentFailure> classifyGatewayCharge(GatewayChargeResponse resp) {
        return switch (resp.outcome()) {
            case SUCCESS, DUPLICATE_REQUEST -> Result.success(resp);
            case TIMEOUT -> Result.failure(new TransientInfrastructureFailure.GatewayTimeout(resp.message()));
            case UNAVAILABLE -> {
                if (resp.message() != null && resp.message().startsWith("CIRCUIT_OPEN")) {
                    yield Result.failure(new TransientInfrastructureFailure.CircuitOpen(resp.message()));
                }
                yield Result.failure(new TransientInfrastructureFailure.GatewayUnavailable(resp.message()));
            }
            case FAILED_INSUFFICIENT_BALANCE ->
                    Result.failure(new BusinessFailure.InsufficientBalance(resp.message()));
            case FAILED_INVALID_DETAILS ->
                    Result.failure(new BusinessFailure.InvalidPaymentDetails(resp.message()));
            case FAILED_REJECTED ->
                    Result.failure(new BusinessFailure.PaymentRejected(resp.message()));
        };
    }

    @Override
    public Result<PaymentResult, RailwayPaymentFailure> verifyPayment(PaymentId paymentId) {
        Contract.requireNonNull(paymentId, "paymentId");
        Optional<Payment> maybePayment = paymentRepository.findById(paymentId);
        if (maybePayment.isEmpty()) {
            return Result.failure(new BusinessFailure.PaymentNotFound("Payment not found: " + paymentId));
        }
        Payment payment = maybePayment.get();
        if (payment.getStatus() == PaymentStatus.SUCCESS
                || payment.getStatus() == PaymentStatus.REFUNDED
                || payment.getStatus() == PaymentStatus.REFUND_PENDING
                || payment.getStatus() == PaymentStatus.FAILED) {
            return Result.success(new PaymentResult(
                    payment, PaymentResult.formatReceipt(payment, false), false));
        }

        GatewayChargeResponse verified = paymentGateway.verifyTransaction(
                payment.getIdempotencyKey(), payment.getTransactionReference());
        Instant now = clock.instant();

        if (verified.isSuccess()) {
            TransactionReference ref = verified.transactionReference() != null
                    ? verified.transactionReference()
                    : TransactionReference.generate("GW-VER");
            payment.markSuccess(ref, now);
            paymentRepository.save(payment);
            outboxPublisher.record(OutboxEventType.PAYMENT_SUCCEEDED, payment.getPaymentId().value(),
                    "reconciled=true,bookingId=" + payment.getBookingId() + ",ref=" + ref);
            notifyListeners(payment, "PAYMENT_RECONCILED_SUCCESS");
            return Result.success(new PaymentResult(
                    payment, PaymentResult.formatReceipt(payment, false), false));
        }

        if (verified.outcome() == GatewayOutcome.TIMEOUT || verified.outcome() == GatewayOutcome.UNAVAILABLE) {
            return Result.failure(new TransientInfrastructureFailure.GatewayTimeout(
                    "Verification still inconclusive for payment " + paymentId));
        }

        payment.markFailed(verified.message(), verified.transactionReference(), now);
        paymentRepository.save(payment);
        outboxPublisher.record(OutboxEventType.PAYMENT_FAILED, payment.getPaymentId().value(),
                "reconciled=true,bookingId=" + payment.getBookingId() + ",reason=" + verified.message());
        notifyListeners(payment, "PAYMENT_RECONCILED_FAILED");
        return Result.failure(new BusinessFailure.PaymentRejected(verified.message()));
    }

    @Override
    public Optional<PaymentStatus> getPaymentStatus(PaymentId paymentId) {
        return paymentRepository.findById(paymentId).map(Payment::getStatus);
    }

    @Override
    public Result<PaymentResult, RailwayPaymentFailure> cancelPayment(PaymentId paymentId, String reason) {
        Contract.requireNonNull(paymentId, "paymentId");
        Optional<Payment> maybePayment = paymentRepository.findById(paymentId);
        if (maybePayment.isEmpty()) {
            return Result.failure(new BusinessFailure.PaymentNotFound("Payment not found: " + paymentId));
        }
        Payment payment = maybePayment.get();
        if (payment.getStatus() == PaymentStatus.UNKNOWN) {
            return Result.failure(new TransientInfrastructureFailure.GatewayTimeout(
                    "Cannot cancel UNKNOWN payment " + paymentId + " before reconciliation"));
        }
        if (payment.getStatus() == PaymentStatus.SUCCESS) {
            return Result.failure(new BusinessFailure.BookingNotEligibleForRefund(
                    "Payment " + paymentId + " is already captured (SUCCESS); initiate a refund instead"));
        }
        if (payment.getStatus() == PaymentStatus.FAILED || payment.getStatus() == PaymentStatus.REFUNDED) {
            return Result.success(new PaymentResult(
                    payment, PaymentResult.formatReceipt(payment, false), false));
        }
        payment.markFailed(reason == null ? "Cancelled by user" : reason, payment.getTransactionReference(), clock.instant());
        paymentRepository.save(payment);
        outboxPublisher.record(OutboxEventType.PAYMENT_FAILED, payment.getPaymentId().value(),
                "cancelled=true,reason=" + payment.getFailureReason());
        notifyListeners(payment, "PAYMENT_CANCELLED");
        return Result.success(new PaymentResult(
                payment, PaymentResult.formatReceipt(payment, false), false));
    }

    @Override
    public Result<Refund, RailwayPaymentFailure> processRefund(RefundRequest request) {
        return refundService.processRefund(request);
    }

    @Override
    public Optional<Payment> findPaymentById(PaymentId paymentId) {
        return paymentRepository.findById(paymentId);
    }

    @Override
    public List<Payment> findPaymentsByBookingId(BookingId bookingId) {
        return paymentRepository.findByBookingId(bookingId);
    }

    @Override
    public List<Payment> getTransactionHistory() {
        return paymentRepository.findAll();
    }

    private void notifyListeners(Payment payment, String eventName) {
        for (PaymentEventListener listener : listeners) {
            listener.onPaymentStateChanged(payment, eventName);
        }
    }
}
