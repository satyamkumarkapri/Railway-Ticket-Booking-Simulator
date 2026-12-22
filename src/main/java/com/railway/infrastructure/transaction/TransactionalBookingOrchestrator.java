package com.railway.infrastructure.transaction;

import com.railway.allocator.SeatAllocator;
import com.railway.domain.enums.BookingStatus;
import com.railway.domain.model.Booking;
import com.railway.domain.model.Seat;
import com.railway.domain.model.Ticket;
import com.railway.domain.model.Train;
import com.railway.domain.valueobject.Money;
import com.railway.domain.valueobject.PNR;
import com.railway.exception.BookingNotFoundException;
import com.railway.exception.InvalidBookingStateException;
import com.railway.exception.SeatUnavailableException;
import com.railway.exception.TrainNotFoundException;
import com.railway.infrastructure.concurrency.BackgroundAuditAndNotificationWorker;
import com.railway.infrastructure.monitoring.CorrelationContext;
import com.railway.infrastructure.monitoring.RailwayMetrics;
import com.railway.infrastructure.persistence.dto.BookingSummaryDto;
import com.railway.infrastructure.persistence.dto.TransactionHistoryDto;
import com.railway.infrastructure.persistence.entity.SeatEntity;
import com.railway.infrastructure.persistence.jpa.SeatJpaRepository;
import com.railway.infrastructure.persistence.repository.TransactionHistoryRepository;
import com.railway.payment.domain.enums.PaymentMethod;
import com.railway.payment.domain.model.Payment;
import com.railway.payment.domain.model.Refund;
import com.railway.payment.domain.valueobject.IdempotencyKey;
import com.railway.payment.domain.valueobject.PaymentRequest;
import com.railway.payment.domain.valueobject.PaymentResult;
import com.railway.payment.domain.valueobject.RefundRequest;
import com.railway.payment.failure.RailwayPaymentFailure;
import com.railway.payment.failure.Result;
import com.railway.payment.outbox.OutboxEventType;
import com.railway.payment.outbox.OutboxPublisher;
import com.railway.payment.payment.service.PaymentService;
import com.railway.payment.refund.RefundService;
import com.railway.repository.BookingRepository;
import com.railway.repository.TrainRepository;
import com.railway.service.BookingConfirmation;
import com.railway.service.BookingRequest;
import com.railway.service.FareCalculator;
import com.railway.service.PnrGenerator;
import com.railway.validation.Contract;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Coordinates ACID database transactions across Part 1 (Bookings/Seats) and Part 2 (Payments/Refunds/Outbox).
 * <p>
 * Crucial architectural rule: external payment gateway calls NEVER hold open a database transaction or row lock.
 * Payment orchestration executes in distinct short transactions:
 * <ol>
 *     <li>TX1: Lock seats, create {@code PENDING} booking, record {@code BOOKING_CREATED}, commit.</li>
 *     <li>External I/O: Invoke {@link PaymentService} outside any open DB transaction.</li>
 *     <li>TX2: Confirm or compensate booking, record ledger + outbox event, commit.</li>
 * </ol>
 */
@Service
public class TransactionalBookingOrchestrator {

    private static final Logger log = LoggerFactory.getLogger(TransactionalBookingOrchestrator.class);

    private final TrainRepository trainRepository;
    private final BookingRepository bookingRepository;
    private final SeatJpaRepository seatJpa;
    private final SeatAllocator seatAllocator;
    private final PnrGenerator pnrGenerator;
    private final FareCalculator fareCalculator;
    private final OutboxPublisher outboxPublisher;
    private final TransactionHistoryRepository transactionHistoryRepository;
    private final BackgroundAuditAndNotificationWorker auditWorker;
    private final RailwayMetrics metrics;
    private final TransactionTemplate txTemplate;

    public TransactionalBookingOrchestrator(TrainRepository trainRepository,
                                            BookingRepository bookingRepository,
                                            SeatJpaRepository seatJpa,
                                            SeatAllocator seatAllocator,
                                            PnrGenerator pnrGenerator,
                                            FareCalculator fareCalculator,
                                            OutboxPublisher outboxPublisher,
                                            TransactionHistoryRepository transactionHistoryRepository,
                                            BackgroundAuditAndNotificationWorker auditWorker,
                                            RailwayMetrics metrics,
                                            PlatformTransactionManager txManager) {
        this.trainRepository = trainRepository;
        this.bookingRepository = bookingRepository;
        this.seatJpa = seatJpa;
        this.seatAllocator = seatAllocator;
        this.pnrGenerator = pnrGenerator;
        this.fareCalculator = fareCalculator;
        this.outboxPublisher = outboxPublisher;
        this.transactionHistoryRepository = transactionHistoryRepository;
        this.auditWorker = auditWorker;
        this.metrics = metrics;
        this.txTemplate = new TransactionTemplate(txManager);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public BookingConfirmation createBookingAtomically(BookingRequest request) {
        return createBookingInternal(request, false);
    }

    /**
     * Deliberately throws after persisting booking + seat allocations + outbox events to verify ACID rollback.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public BookingConfirmation createBookingAndForceRollback(BookingRequest request) {
        return createBookingInternal(request, true);
    }

    private BookingConfirmation createBookingInternal(BookingRequest request, boolean forceFailureBeforeCommit) {
        Contract.requireNonNull(request, "bookingRequest");
        long startNanos = System.nanoTime();
        try {
            Train train = trainRepository.findByTrainNumber(request.trainNumber())
                    .orElseThrow(() -> new TrainNotFoundException("Train not found: " + request.trainNumber()));

            // Pessimistically lock available seats for this train & class inside the active transaction
            List<SeatEntity> lockedAvailable = seatJpa.findAvailableSeatsForUpdate(
                    train.getTrainId().value(), request.travelClass());
            if (lockedAvailable.size() < request.seatCount()) {
                metrics.recordSeatAllocationFailure();
                throw new SeatUnavailableException("Insufficient seats under transaction lock in "
                        + request.travelClass() + " on train " + request.trainNumber());
            }

            var allocation = seatAllocator.allocateSeats(
                    train, request.travelClass(), request.seatCount(), request.seatPreference());
            if (allocation instanceof com.railway.allocator.AllocationResult.Failure failure) {
                metrics.recordSeatAllocationFailure();
                throw new SeatUnavailableException(failure.reason());
            }
            List<Seat> allocatedSeats = ((com.railway.allocator.AllocationResult.Success) allocation).seats();
            String note = ((com.railway.allocator.AllocationResult.Success) allocation).strategyNote();

            Money fare = fareCalculator.calculateFare(train, request.travelClass(), allocatedSeats.size());
            PNR pnr = pnrGenerator.generateUniquePnr();

            Booking booking = Booking.createPending(
                    com.railway.domain.identifier.BookingId.generate(),
                    pnr,
                    request.passenger(),
                    train,
                    request.travelClass(),
                    request.journeyDate(),
                    allocatedSeats,
                    fare
            );
            booking.confirm();
            bookingRepository.save(booking);

            String seatList = allocatedSeats.stream().map(s -> s.getSeatId().value()).reduce((a, b) -> a + "," + b).orElse("");
            recordOutboxInCurrentTransaction(OutboxEventType.SEAT_ALLOCATED, booking.getBookingId().value(),
                    "train=" + train.getTrainNumber() + ",seats=" + seatList);
            recordOutboxInCurrentTransaction(OutboxEventType.BOOKING_CREATED, booking.getBookingId().value(),
                    "pnr=" + pnr + ",farePaise=" + fare.getAmountInPaise());

            if (forceFailureBeforeCommit) {
                throw new SimulatedTransactionRollbackException(
                        "Simulated failure after DB writes for booking " + pnr + " — rolling back transaction");
            }

            Ticket ticket = Ticket.fromConfirmedBooking(booking);
            metrics.recordBookingSuccess();
            auditWorker.enqueueAudit(new BackgroundAuditAndNotificationWorker.WorkItem(
                    CorrelationContext.getCorrelationId(),
                    CorrelationContext.getRequestId(),
                    "SYSTEM",
                    "BOOKING_CONFIRMED",
                    "BOOKING",
                    booking.getBookingId().value(),
                    "SUCCESS",
                    "pnr=" + pnr + ",seats=" + seatList
            ));
            return new BookingConfirmation(booking, ticket, note);
        } finally {
            metrics.recordDbTransactionLatencyNanos(System.nanoTime() - startNanos);
        }
    }

    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public Booking cancelBookingAtomically(PNR pnr) {
        Contract.requireNonNull(pnr, "pnr");
        Booking booking = bookingRepository.findByPnr(pnr)
                .orElseThrow(() -> new BookingNotFoundException("No booking found for PNR: " + pnr));

        if (booking.getStatus() == BookingStatus.CANCELLED) {
            throw new InvalidBookingStateException("Booking " + pnr + " is already CANCELLED");
        }
        if (booking.getStatus() == BookingStatus.FAILED) {
            throw new InvalidBookingStateException("Booking " + pnr + " is FAILED and cannot be cancelled");
        }

        List<Seat> released = booking.cancel();
        seatAllocator.releaseSeats(booking.getTrain(), released);
        bookingRepository.save(booking);

        recordOutboxInCurrentTransaction(OutboxEventType.BOOKING_CANCELLED, booking.getBookingId().value(),
                "pnr=" + pnr + ",releasedSeats=" + released.size());

        auditWorker.enqueueAudit(new BackgroundAuditAndNotificationWorker.WorkItem(
                CorrelationContext.getCorrelationId(),
                CorrelationContext.getRequestId(),
                "SYSTEM",
                "BOOKING_CANCELLED",
                "BOOKING",
                booking.getBookingId().value(),
                "SUCCESS",
                "pnr=" + pnr
        ));
        return booking;
    }

    /**
     * Two-phase transaction coordination with Part 2 PaymentService:
     * TX1 reserves seats & saves PENDING booking -> external PaymentService runs outside DB TX -> TX2 finalizes.
     */
    public CoordinatedPaymentBookingOutcome bookWithCoordinatedPayment(BookingRequest request,
                                                                      PaymentService paymentService,
                                                                      PaymentMethod paymentMethod,
                                                                      String maskedDetails,
                                                                      IdempotencyKey idempotencyKey) {
        Contract.requireNonNull(request, "request");
        Contract.requireNonNull(paymentService, "paymentService");

        // TX1: reserve seats & persist PENDING booking (short transaction, immediately released)
        Booking pending = txTemplate.execute(status -> {
            Train train = trainRepository.findByTrainNumber(request.trainNumber())
                    .orElseThrow(() -> new TrainNotFoundException("Train not found: " + request.trainNumber()));
            seatJpa.findAvailableSeatsForUpdate(train.getTrainId().value(), request.travelClass());
            var allocation = seatAllocator.allocateSeats(
                    train, request.travelClass(), request.seatCount(), request.seatPreference());
            if (allocation instanceof com.railway.allocator.AllocationResult.Failure failure) {
                throw new SeatUnavailableException(failure.reason());
            }
            List<Seat> reserved = ((com.railway.allocator.AllocationResult.Success) allocation).seats();
            Money fare = fareCalculator.calculateFare(train, request.travelClass(), reserved.size());
            PNR pnr = pnrGenerator.generateUniquePnr();

            Booking b = Booking.createPending(
                    com.railway.domain.identifier.BookingId.generate(),
                    pnr,
                    request.passenger(),
                    train,
                    request.travelClass(),
                    request.journeyDate(),
                    reserved,
                    fare
            );
            bookingRepository.save(b);
            outboxPublisher.record(OutboxEventType.BOOKING_CREATED, b.getBookingId().value(),
                    "status=PENDING,pnr=" + pnr);
            return b;
        });

        // External gateway interaction OUTSIDE any open database transaction!
        PaymentRequest payReq = PaymentRequest.builder()
                .bookingId(pending.getBookingId())
                .amount(pending.getTotalFare())
                .paymentMethod(paymentMethod)
                .idempotencyKey(idempotencyKey != null ? idempotencyKey : IdempotencyKey.generate())
                .paymentDetails(maskedDetails)
                .build();
        Result<PaymentResult, RailwayPaymentFailure> payOutcome = paymentService.initiatePayment(payReq);

        // TX2: finalize booking + write durable financial transaction ledger + outbox event
        return txTemplate.execute(status -> {
            Booking latest = bookingRepository.findById(pending.getBookingId()).orElseThrow();
            if (payOutcome instanceof Result.Success<PaymentResult, RailwayPaymentFailure> success) {
                Payment payment = success.value().payment();
                latest.confirm();
                bookingRepository.save(latest);
                recordTransactionLedger(latest, payment, null, "PAYMENT_CAPTURE",
                        payment.getAmount().getAmountInPaise(), "SUCCESS");
                outboxPublisher.record(OutboxEventType.BOOKING_PAYMENT_CONFIRMED, latest.getBookingId().value(),
                        "pnr=" + latest.getPnr() + ",paymentId=" + payment.getPaymentId());
                metrics.recordBookingSuccess();
                return new CoordinatedPaymentBookingOutcome(latest, payment, true, "Booking confirmed with payment");
            }

            RailwayPaymentFailure failure = ((Result.Failure<PaymentResult, RailwayPaymentFailure>) payOutcome).error();
            metrics.recordPaymentFailure();
            if (failure.isOutcomeUnknown()) {
                // Keep booking safely PENDING for reconciliation
                return new CoordinatedPaymentBookingOutcome(latest, null, false,
                        "Payment outcome UNKNOWN; seats retained pending reconciliation");
            }
            List<Seat> released = latest.markFailed(failure.message());
            seatAllocator.releaseSeats(latest.getTrain(), released);
            bookingRepository.save(latest);
            outboxPublisher.record(OutboxEventType.BOOKING_COMPENSATION_TRIGGERED, latest.getBookingId().value(),
                    "reason=" + failure.code());
            return new CoordinatedPaymentBookingOutcome(latest, null, false,
                    "Payment failed (" + failure.code() + "); seats released cleanly");
        });
    }

    @Transactional(propagation = Propagation.REQUIRED, rollbackFor = Exception.class)
    public Result<Refund, RailwayPaymentFailure> registerRefundTransactionally(RefundService refundService,
                                                                             RefundRequest request) {
        Result<Refund, RailwayPaymentFailure> res = refundService.processRefund(request);
        if (res instanceof Result.Success<Refund, RailwayPaymentFailure> ok) {
            Refund refund = ok.value();
            transactionHistoryRepository.record(new TransactionHistoryDto(
                    "TXN-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase(),
                    refund.getBookingId().value(),
                    refund.getPaymentId().value(),
                    refund.getRefundId().value(),
                    "REFUND_SETTLEMENT",
                    refund.getNetRefundAmount().getAmountInPaise(),
                    refund.getNetRefundAmount().getCurrency().getCurrencyCode(),
                    refund.getTransactionReference() != null ? refund.getTransactionReference().value() : null,
                    refund.getStatus().name(),
                    CorrelationContext.getCorrelationId(),
                    Instant.now()
            ));
        }
        return res;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordOutboxInCurrentTransaction(OutboxEventType eventType, String aggregateId, String payload) {
        outboxPublisher.record(eventType, aggregateId, payload);
    }

    @Transactional(readOnly = true)
    public Optional<BookingSummaryDto> findBookingSummaryByPnr(PNR pnr) {
        return bookingRepository.findByPnr(pnr).map(this::toSummary);
    }

    @Transactional(readOnly = true)
    public List<BookingSummaryDto> getAllBookingSummaries() {
        return bookingRepository.findAll().stream().map(this::toSummary).toList();
    }

    private BookingSummaryDto toSummary(Booking b) {
        return new BookingSummaryDto(
                b.getBookingId().value(),
                b.getPnr().value(),
                b.getPassenger().getPassengerId().value(),
                b.getPassenger().getFullName(),
                b.getTrain().getTrainNumber(),
                b.getTrain().getTrainName(),
                b.getTravelClass(),
                b.getJourneyDate(),
                b.getBookingDate(),
                b.getTotalFare().getAmountInPaise(),
                b.getTotalFare().getCurrency().getCurrencyCode(),
                b.getStatus()
        );
    }

    private void recordTransactionLedger(Booking booking,
                                         Payment payment,
                                         Refund refund,
                                         String type,
                                         long amountPaise,
                                         String status) {
        transactionHistoryRepository.record(new TransactionHistoryDto(
                "TXN-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase(),
                booking.getBookingId().value(),
                payment != null ? payment.getPaymentId().value() : null,
                refund != null ? refund.getRefundId().value() : null,
                type,
                amountPaise,
                booking.getTotalFare().getCurrency().getCurrencyCode(),
                payment != null && payment.getTransactionReference() != null
                        ? payment.getTransactionReference().value() : null,
                status,
                CorrelationContext.getCorrelationId(),
                Instant.now()
        ));
    }

    public record CoordinatedPaymentBookingOutcome(
            Booking booking,
            Payment payment,
            boolean confirmed,
            String message
    ) {
    }

    public static class SimulatedTransactionRollbackException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public SimulatedTransactionRollbackException(String message) {
            super(message);
        }
    }
}
