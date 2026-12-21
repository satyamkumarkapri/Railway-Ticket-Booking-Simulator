package com.railway.payment.saga;

import com.railway.allocator.SeatAllocator;
import com.railway.domain.enums.BookingStatus;
import com.railway.domain.model.Booking;
import com.railway.payment.domain.enums.PaymentMethod;
import com.railway.payment.domain.enums.PaymentStatus;
import com.railway.payment.domain.model.Payment;
import com.railway.payment.domain.valueobject.IdempotencyKey;
import com.railway.payment.domain.valueobject.PaymentRequest;
import com.railway.payment.domain.valueobject.PaymentResult;
import com.railway.payment.failure.RailwayPaymentFailure;
import com.railway.payment.failure.Result;
import com.railway.payment.outbox.OutboxEventType;
import com.railway.payment.outbox.OutboxPublisher;
import com.railway.payment.payment.service.PaymentService;
import com.railway.repository.BookingRepository;
import com.railway.validation.Contract;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Orchestration-based Saga coordinating Part 1's {@link Booking} + {@link SeatAllocator}
 * with Part 2's {@link PaymentService} and {@link OutboxPublisher}.
 * <p>
 * <b>Workflow safety guarantee:</b>
 * <ul>
 *     <li>If payment succeeds -> confirms booking and emits {@code BOOKING_PAYMENT_CONFIRMED}.</li>
 *     <li>If payment definitively fails -> executes {@link PaymentCompensationCommand} to mark
 *         the booking {@code FAILED}, release reserved seats, and emit {@code BOOKING_COMPENSATION_TRIGGERED}.</li>
 *     <li>If payment outcome is {@code UNKNOWN} (timeout) -> NEVER releases seats! Keeps booking
 *         safely in {@code PENDING} until {@link #reconcile(BookingPaymentSagaContext)} resolves it.</li>
 * </ul>
 */
public class BookingPaymentSaga {

    private static final Logger log = LoggerFactory.getLogger(BookingPaymentSaga.class);

    private final PaymentService paymentService;
    private final SeatAllocator seatAllocator;
    private final BookingRepository bookingRepository;
    private final OutboxPublisher outboxPublisher;

    public BookingPaymentSaga(PaymentService paymentService,
                              SeatAllocator seatAllocator,
                              BookingRepository bookingRepository,
                              OutboxPublisher outboxPublisher) {
        this.paymentService = Contract.requireNonNull(paymentService, "paymentService");
        this.seatAllocator = Contract.requireNonNull(seatAllocator, "seatAllocator");
        this.bookingRepository = Contract.requireNonNull(bookingRepository, "bookingRepository");
        this.outboxPublisher = Contract.requireNonNull(outboxPublisher, "outboxPublisher");
    }

    public BookingPaymentSagaContext execute(Booking pendingBooking,
                                             PaymentMethod method,
                                             String paymentDetails,
                                             IdempotencyKey idempotencyKey) {
        Contract.requireNonNull(pendingBooking, "pendingBooking");
        Contract.require(pendingBooking.getStatus() == BookingStatus.PENDING,
                "Saga expects a PENDING booking with reserved seats");

        BookingPaymentSagaContext ctx = new BookingPaymentSagaContext(pendingBooking);
        ctx.transitionTo(SagaState.SEATS_RESERVED, pendingBooking.getSelectedSeats().size() + " seat(s) held");

        PaymentRequest payRequest = PaymentRequest.builder()
                .bookingId(pendingBooking.getBookingId())
                .amount(pendingBooking.getTotalFare())
                .paymentMethod(method)
                .idempotencyKey(idempotencyKey != null ? idempotencyKey : IdempotencyKey.generate())
                .paymentDetails(paymentDetails)
                .build();

        ctx.transitionTo(SagaState.PAYMENT_INITIATED, "key=" + payRequest.idempotencyKey());
        Result<PaymentResult, RailwayPaymentFailure> paymentOutcome = paymentService.initiatePayment(payRequest);

        // Attach created payment entity if persisted
        paymentService.findPaymentsByBookingId(pendingBooking.getBookingId()).stream()
                .filter(p -> p.getIdempotencyKey().equals(payRequest.idempotencyKey()))
                .findFirst()
                .ifPresent(ctx::setPayment);

        if (paymentOutcome instanceof Result.Success<PaymentResult, RailwayPaymentFailure> success) {
            ctx.setPayment(success.value().payment());
            return confirmBooking(ctx);
        }

        RailwayPaymentFailure failure = ((Result.Failure<PaymentResult, RailwayPaymentFailure>) paymentOutcome).error();
        if (failure.isOutcomeUnknown()) {
            // CRITICAL: Do NOT release seats on timeout! Keep booking safely PENDING for reconciliation.
            ctx.transitionTo(SagaState.PAYMENT_UNKNOWN_PENDING_RECONCILIATION,
                    "Timeout occurred — seats retained safely pending reconciliation: " + failure.message());
            log.warn("Saga booking={} held in PENDING with seats reserved (UNKNOWN payment outcome)",
                    pendingBooking.getBookingId());
            return ctx;
        }

        // Definitively failed payment -> run compensating action to release seats.
        return compensate(ctx, failure.code() + ": " + failure.message());
    }

    /**
     * Reconciles a saga stuck in {@link SagaState#PAYMENT_UNKNOWN_PENDING_RECONCILIATION}.
     */
    public BookingPaymentSagaContext reconcile(BookingPaymentSagaContext ctx) {
        Contract.requireNonNull(ctx, "sagaContext");
        if (ctx.getState() != SagaState.PAYMENT_UNKNOWN_PENDING_RECONCILIATION) {
            return ctx;
        }
        Payment payment = ctx.getPayment();
        if (payment == null) {
            return compensate(ctx, "No payment record found during reconciliation");
        }

        Result<PaymentResult, RailwayPaymentFailure> verified = paymentService.verifyPayment(payment.getPaymentId());
        if (verified instanceof Result.Success<PaymentResult, RailwayPaymentFailure> success) {
            ctx.setPayment(success.value().payment());
            if (success.value().payment().getStatus() == PaymentStatus.SUCCESS) {
                return confirmBooking(ctx);
            }
            return compensate(ctx, "Reconciliation confirmed payment failed");
        }

        RailwayPaymentFailure failure = ((Result.Failure<PaymentResult, RailwayPaymentFailure>) verified).error();
        if (failure.isOutcomeUnknown()) {
            // Still inconclusive — keep seats safely reserved!
            ctx.transitionTo(SagaState.PAYMENT_UNKNOWN_PENDING_RECONCILIATION,
                    "Still unknown after verification attempt: " + failure.message());
            return ctx;
        }

        return compensate(ctx, "Reconciliation confirmed failure: " + failure.message());
    }

    private BookingPaymentSagaContext confirmBooking(BookingPaymentSagaContext ctx) {
        ctx.transitionTo(SagaState.PAYMENT_VERIFIED,
                ctx.getPayment() != null ? "tx=" + ctx.getPayment().getTransactionReference() : "verified");
        Booking booking = ctx.getBooking();
        booking.confirm();
        bookingRepository.save(booking);
        outboxPublisher.record(OutboxEventType.BOOKING_PAYMENT_CONFIRMED, booking.getBookingId().value(),
                "pnr=" + booking.getPnr() + ",paymentId="
                        + (ctx.getPayment() != null ? ctx.getPayment().getPaymentId() : "N/A"));
        ctx.transitionTo(SagaState.BOOKING_CONFIRMED, "PNR=" + booking.getPnr());
        log.info("Saga CONFIRMED booking={} PNR={}", booking.getBookingId(), booking.getPnr());
        return ctx;
    }

    private BookingPaymentSagaContext compensate(BookingPaymentSagaContext ctx, String reason) {
        ctx.transitionTo(SagaState.COMPENSATING, reason);
        Booking booking = ctx.getBooking();
        PaymentCompensationCommand command = new PaymentCompensationCommand(
                booking, seatAllocator, bookingRepository, reason);
        int released = command.execute().size();
        outboxPublisher.record(OutboxEventType.BOOKING_COMPENSATION_TRIGGERED, booking.getBookingId().value(),
                "releasedSeats=" + released + ",reason=" + reason);
        ctx.transitionTo(SagaState.COMPENSATED_FAILED,
                "Released " + released + " seat(s); booking marked FAILED");
        return ctx;
    }
}
