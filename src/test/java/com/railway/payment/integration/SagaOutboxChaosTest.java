package com.railway.payment.integration;

import com.railway.allocator.AllocationResult;
import com.railway.config.AppConfig;
import com.railway.domain.enums.BookingStatus;
import com.railway.domain.enums.SeatStatus;
import com.railway.domain.enums.TravelClass;
import com.railway.domain.identifier.BookingId;
import com.railway.domain.model.Booking;
import com.railway.domain.model.Passenger;
import com.railway.domain.model.Seat;
import com.railway.domain.model.Train;
import com.railway.domain.valueobject.Money;
import com.railway.domain.valueobject.SeatPreference;
import com.railway.payment.circuitbreaker.CircuitBreaker;
import com.railway.payment.circuitbreaker.CircuitBreakerConfig;
import com.railway.payment.domain.enums.OutboxStatus;
import com.railway.payment.domain.enums.PaymentMethod;
import com.railway.payment.domain.enums.PaymentStatus;
import com.railway.payment.domain.valueobject.IdempotencyKey;
import com.railway.payment.domain.valueobject.PaymentRequest;
import com.railway.payment.domain.valueobject.PaymentResult;
import com.railway.payment.domain.valueobject.TransactionReference;
import com.railway.payment.failure.RailwayPaymentFailure;
import com.railway.payment.failure.Result;
import com.railway.payment.idempotency.InMemoryIdempotencyStore;
import com.railway.payment.outbox.DefaultOutboxPublisher;
import com.railway.payment.outbox.IdempotentEventConsumer;
import com.railway.payment.outbox.InMemoryOutboxRepository;
import com.railway.payment.outbox.OutboxEvent;
import com.railway.payment.outbox.OutboxEventType;
import com.railway.payment.payment.gateway.FailureInjectionPolicy;
import com.railway.payment.payment.gateway.GatewayChargeRequest;
import com.railway.payment.payment.gateway.GatewayChargeResponse;
import com.railway.payment.payment.gateway.GatewayOutcome;
import com.railway.payment.payment.gateway.PaymentGateway;
import com.railway.payment.payment.gateway.ResilientPaymentGatewayProxy;
import com.railway.payment.payment.gateway.SimulatedPaymentGateway;
import com.railway.payment.payment.processor.PaymentMethodFactory;
import com.railway.payment.payment.service.DefaultPaymentService;
import com.railway.payment.refund.CancellationChargePolicy;
import com.railway.payment.refund.DefaultRefundService;
import com.railway.payment.repository.InMemoryPaymentRepository;
import com.railway.payment.repository.InMemoryRefundRepository;
import com.railway.payment.retry.RetryExecutor;
import com.railway.payment.retry.RetryPolicy;
import com.railway.payment.saga.BookingPaymentSagaContext;
import com.railway.payment.saga.SagaState;
import com.railway.service.FareCalculator;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class SagaOutboxChaosTest {

    private Booking createPendingBooking(AppConfig part1, String trainNumber, TravelClass cls, int seatCount) {
        Train train = part1.getTrainRepository().findByTrainNumber(trainNumber).orElseThrow();
        Passenger pax = part1.getPassengerRepository().findAll().getFirst();
        AllocationResult alloc = part1.getSeatAllocator().allocateSeats(train, cls, seatCount, SeatPreference.any());
        List<Seat> seats = ((AllocationResult.Success) alloc).seats();
        Money fare = part1.getFareCalculator().calculateFare(train, cls, seatCount);
        Booking pending = Booking.createPending(
                BookingId.generate(),
                part1.getPnrGenerator().generateUniquePnr(),
                pax, train, cls, LocalDate.now(), seats, fare);
        part1.getBookingRepository().save(pending);
        return pending;
    }

    @Test
    void sagaConfirmsBookingCompensatesFailureAndHoldsSeatsOnTimeout() {
        PaymentModuleConfig cfg = new PaymentModuleConfig();
        AppConfig part1 = cfg.getPart1Config();

        // 1. Happy path -> CONFIRMED
        Booking b1 = createPendingBooking(part1, "12952", TravelClass.THIRD_AC, 2);
        BookingPaymentSagaContext okCtx = cfg.getBookingPaymentSaga().execute(
                b1, PaymentMethod.UPI, "aarav@oksbi", IdempotencyKey.generate());
        assertEquals(SagaState.BOOKING_CONFIRMED, okCtx.getState());
        assertEquals(BookingStatus.CONFIRMED, b1.getStatus());
        assertTrue(b1.getSelectedSeats().stream().allMatch(s -> s.getStatus() == SeatStatus.BOOKED));

        // 2. Definitively failed payment -> compensates & releases seats!
        Booking b2 = createPendingBooking(part1, "12952", TravelClass.THIRD_AC, 2);
        List<Seat> b2Seats = b2.getSelectedSeats();
        cfg.getSimulatedGateway().enqueueOutcome(GatewayOutcome.FAILED_REJECTED);
        BookingPaymentSagaContext failCtx = cfg.getBookingPaymentSaga().execute(
                b2, PaymentMethod.UPI, "aarav@oksbi", IdempotencyKey.generate());
        assertEquals(SagaState.COMPENSATED_FAILED, failCtx.getState());
        assertEquals(BookingStatus.FAILED, b2.getStatus());
        assertTrue(b2.getSelectedSeats().isEmpty());
        assertTrue(b2Seats.stream().allMatch(s -> s.getStatus() == SeatStatus.AVAILABLE));

        // 3. Timeout -> NEVER releases seats! Holds PENDING safely until reconciled.
        Booking b3 = createPendingBooking(part1, "12952", TravelClass.THIRD_AC, 1);
        List<Seat> b3Seats = b3.getSelectedSeats();
        cfg.getSimulatedGateway().setTimeoutActuallyCaptures(true);
        cfg.getSimulatedGateway().enqueueOutcome(GatewayOutcome.TIMEOUT);
        BookingPaymentSagaContext tmoCtx = cfg.getBookingPaymentSaga().execute(
                b3, PaymentMethod.CREDIT_CARD, "VISA-4242", IdempotencyKey.generate());
        assertEquals(SagaState.PAYMENT_UNKNOWN_PENDING_RECONCILIATION, tmoCtx.getState());
        assertEquals(BookingStatus.PENDING, b3.getStatus());
        assertTrue(b3Seats.stream().allMatch(s -> s.getStatus() == SeatStatus.RESERVED));

        // Reconcile -> transitions cleanly to CONFIRMED!
        BookingPaymentSagaContext reconciled = cfg.getBookingPaymentSaga().reconcile(tmoCtx);
        assertEquals(SagaState.BOOKING_CONFIRMED, reconciled.getState());
        assertEquals(BookingStatus.CONFIRMED, b3.getStatus());
        assertTrue(b3Seats.stream().allMatch(s -> s.getStatus() == SeatStatus.BOOKED));

        // Outbox recorded lifecycle events
        assertTrue(cfg.getOutboxRepository().findAll().stream()
                .anyMatch(e -> e.eventType() == OutboxEventType.BOOKING_PAYMENT_CONFIRMED));
        assertTrue(cfg.getOutboxRepository().findAll().stream()
                .anyMatch(e -> e.eventType() == OutboxEventType.BOOKING_COMPENSATION_TRIGGERED));
    }

    @Test
    void outboxRetriesFailedDeliveryMovesToDeadLetterAndDeduplicatesConsumers() throws Exception {
        InMemoryOutboxRepository repo = new InMemoryOutboxRepository();
        DefaultOutboxPublisher publisher = new DefaultOutboxPublisher(repo, Clock.systemUTC(), 2);

        AtomicInteger sideEffects = new AtomicInteger();
        IdempotentEventConsumer consumer = new IdempotentEventConsumer(evt -> sideEffects.incrementAndGet());
        publisher.subscribe(consumer);

        OutboxEvent event = publisher.record(OutboxEventType.PAYMENT_SUCCEEDED, "PAY-1", "amount=1000");
        assertEquals(1, publisher.publishPending());
        assertEquals(OutboxStatus.PUBLISHED, repo.findById(event.eventId()).orElseThrow().processingStatus());

        // Deliver exact same event again directly -> zero duplicate side effect
        consumer.accept(event);
        assertEquals(1, sideEffects.get());
        assertEquals(1, consumer.getDuplicatesIgnored());

        // Dead letter test on permanently failing consumer
        DefaultOutboxPublisher failingPub = new DefaultOutboxPublisher(new InMemoryOutboxRepository(), Clock.systemUTC(), 2);
        failingPub.subscribe(e -> { throw new RuntimeException("broker down"); });
        OutboxEvent failing = failingPub.record(OutboxEventType.PAYMENT_FAILED, "PAY-2", "err");
        failingPub.publishPending();
        assertEquals(OutboxStatus.FAILED, failingPub.getRepository().findById(failing.eventId()).orElseThrow().processingStatus());
        failingPub.publishPending();
        assertEquals(OutboxStatus.DEAD_LETTER, failingPub.getRepository().findById(failing.eventId()).orElseThrow().processingStatus());
    }

    @Test
    void integratesPart1FareCalculatorAdapter() {
        PaymentModuleConfig cfg = new PaymentModuleConfig();
        FareCalculator adapter = cfg.getPart1FareCalculatorAdapter();
        Train rajdhani = cfg.getPart1Config().getTrainRepository().findByTrainNumber("12952").orElseThrow();
        Money fare = adapter.calculateFare(rajdhani, TravelClass.THIRD_AC, 2);
        assertTrue(fare.isPositive());
    }

    @Test
    void chaosTestWithDeterministic30PercentFailureRateEnsuresZeroDuplicateCharges() {
        Clock clock = Clock.systemUTC();
        SimulatedPaymentGateway gateway = new SimulatedPaymentGateway(clock);
        gateway.setFailureInjectionPolicy(FailureInjectionPolicy.seededChaos(2026L, 0.30));
        gateway.setTimeoutActuallyCaptures(true);

        CircuitBreaker breaker = new CircuitBreaker("chaos-gw",
                new CircuitBreakerConfig(5, Duration.ofSeconds(30), 2), clock);
        ResilientPaymentGatewayProxy proxy = new ResilientPaymentGatewayProxy(gateway, breaker);
        InMemoryPaymentRepository pRepo = new InMemoryPaymentRepository();
        DefaultOutboxPublisher outbox = new DefaultOutboxPublisher(new InMemoryOutboxRepository(), clock, 3);
        RetryExecutor retry = new RetryExecutor(RetryPolicy.builder()
                .maxAttempts(2)
                .initialDelay(Duration.ZERO)
                .sleeper(ms -> {})
                .build());
        DefaultRefundService rSvc = new DefaultRefundService(
                pRepo, new InMemoryRefundRepository(), proxy,
                new InMemoryIdempotencyStore(), outbox, CancellationChargePolicy.standardRailwayPolicy(), clock);
        DefaultPaymentService pSvc = new DefaultPaymentService(
                pRepo, proxy, PaymentMethodFactory.defaultFactory(),
                new InMemoryIdempotencyStore(), retry, outbox, rSvc, clock);

        int totalRequests = 60;
        for (int i = 0; i < totalRequests; i++) {
            PaymentRequest req = PaymentRequest.builder()
                    .bookingId(BookingId.of("BKG-CHAOS-" + i))
                    .amount(Money.ofRupees(500 + i))
                    .paymentMethod(PaymentMethod.UPI)
                    .idempotencyKey(IdempotencyKey.of("CHAOS-KEY-" + i))
                    .paymentDetails("pax" + i + "@oksbi")
                    .build();
            pSvc.initiatePayment(req);
            // Replay exact same request immediately to verify idempotency under chaos!
            pSvc.initiatePayment(req);
        }

        // Reconcile every UNKNOWN payment safely
        pSvc.getTransactionHistory().stream()
                .filter(p -> p.getStatus() == PaymentStatus.UNKNOWN)
                .forEach(p -> pSvc.verifyPayment(p.getPaymentId()));

        // Acceptance invariant: actual charge count == distinct captured idempotency keys (ZERO double charges!)
        assertEquals(gateway.getDistinctCapturedKeysCount(), gateway.getActualChargeCount());
        assertTrue(gateway.getActualChargeCount() > 0);
        // After reconciliation, zero payments remain stuck in UNKNOWN
        assertEquals(0, pSvc.getTransactionHistory().stream()
                .filter(p -> p.getStatus() == PaymentStatus.UNKNOWN)
                .count());
    }
}
