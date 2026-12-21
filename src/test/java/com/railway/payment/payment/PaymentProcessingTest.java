package com.railway.payment.payment;

import com.railway.domain.identifier.BookingId;
import com.railway.domain.valueobject.Money;
import com.railway.payment.circuitbreaker.CircuitBreaker;
import com.railway.payment.circuitbreaker.CircuitBreakerConfig;
import com.railway.payment.domain.enums.PaymentMethod;
import com.railway.payment.domain.enums.PaymentStatus;
import com.railway.payment.domain.valueobject.IdempotencyKey;
import com.railway.payment.domain.valueobject.PaymentRequest;
import com.railway.payment.domain.valueobject.PaymentResult;
import com.railway.payment.failure.BusinessFailure;
import com.railway.payment.failure.RailwayPaymentFailure;
import com.railway.payment.failure.Result;
import com.railway.payment.failure.TransientInfrastructureFailure;
import com.railway.payment.idempotency.InMemoryIdempotencyStore;
import com.railway.payment.outbox.DefaultOutboxPublisher;
import com.railway.payment.outbox.InMemoryOutboxRepository;
import com.railway.payment.payment.gateway.GatewayOutcome;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class PaymentProcessingTest {

    private SimulatedPaymentGateway gateway;
    private InMemoryPaymentRepository paymentRepo;
    private DefaultPaymentService paymentService;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.systemUTC();
        gateway = new SimulatedPaymentGateway(clock);
        paymentRepo = new InMemoryPaymentRepository();
        InMemoryRefundRepository refundRepo = new InMemoryRefundRepository();
        DefaultOutboxPublisher outbox = new DefaultOutboxPublisher(new InMemoryOutboxRepository(), clock, 3);
        CircuitBreaker breaker = new CircuitBreaker("test-gw",
                new CircuitBreakerConfig(5, Duration.ofSeconds(10), 2), clock);
        ResilientPaymentGatewayProxy proxy = new ResilientPaymentGatewayProxy(gateway, breaker);
        RetryExecutor retry = new RetryExecutor(RetryPolicy.builder()
                .maxAttempts(3)
                .initialDelay(Duration.ZERO)
                .sleeper(ms -> {})
                .build());
        DefaultRefundService refundService = new DefaultRefundService(
                paymentRepo, refundRepo, proxy, new InMemoryIdempotencyStore(),
                outbox, CancellationChargePolicy.standardRailwayPolicy(), clock);
        paymentService = new DefaultPaymentService(
                paymentRepo, proxy, PaymentMethodFactory.defaultFactory(),
                new InMemoryIdempotencyStore(), retry, outbox, refundService, clock);
    }

    @Test
    void processesAllSupportedPaymentMethodsSuccessfully() {
        record Case(PaymentMethod method, String details) {}
        Case[] cases = {
                new Case(PaymentMethod.UPI, "sarthak@oksbi"),
                new Case(PaymentMethod.CREDIT_CARD, "VISA-4242"),
                new Case(PaymentMethod.DEBIT_CARD, "RUPAY-9876"),
                new Case(PaymentMethod.NET_BANKING, "HDFC"),
                new Case(PaymentMethod.WALLET, "IRCTC-WALLET")
        };

        for (Case c : cases) {
            PaymentRequest req = PaymentRequest.builder()
                    .bookingId(BookingId.generate())
                    .amount(Money.ofRupees(1200))
                    .paymentMethod(c.method())
                    .paymentDetails(c.details())
                    .build();
            Result<PaymentResult, RailwayPaymentFailure> res = paymentService.initiatePayment(req);
            assertInstanceOf(Result.Success.class, res);
            PaymentResult ok = ((Result.Success<PaymentResult, RailwayPaymentFailure>) res).value();
            assertEquals(PaymentStatus.SUCCESS, ok.payment().getStatus());
            assertNotNull(ok.payment().getTransactionReference());
            assertTrue(ok.receiptMessage().contains("RAILWAY PAYMENT RECEIPT"));
        }
        assertEquals(5, gateway.getActualChargeCount());
    }

    @Test
    void rejectsRawCardNumberAndBusinessFailureWithoutRetry() {
        PaymentRequest rawCard = PaymentRequest.builder()
                .bookingId(BookingId.generate())
                .amount(Money.ofRupees(500))
                .paymentMethod(PaymentMethod.CREDIT_CARD)
                .paymentDetails("4111111111111111")
                .build();
        Result<PaymentResult, RailwayPaymentFailure> invalid = paymentService.initiatePayment(rawCard);
        assertInstanceOf(BusinessFailure.InvalidPaymentDetails.class,
                ((Result.Failure<PaymentResult, RailwayPaymentFailure>) invalid).error());
        assertEquals(0, gateway.getGatewayCallCount());

        gateway.enqueueOutcome(GatewayOutcome.FAILED_INSUFFICIENT_BALANCE);
        PaymentRequest validReq = PaymentRequest.builder()
                .bookingId(BookingId.generate())
                .amount(Money.ofRupees(500))
                .paymentMethod(PaymentMethod.UPI)
                .paymentDetails("user@okaxis")
                .build();
        Result<PaymentResult, RailwayPaymentFailure> rejected = paymentService.initiatePayment(validReq);
        assertInstanceOf(BusinessFailure.InsufficientBalance.class,
                ((Result.Failure<PaymentResult, RailwayPaymentFailure>) rejected).error());
        assertEquals(1, gateway.getGatewayCallCount()); // No retry on business failure
    }

    @Test
    void timeoutMarksPaymentUnknownDoesNotBlindlyRetryAndReconcilesSafely() {
        gateway.setTimeoutActuallyCaptures(true);
        gateway.enqueueOutcome(GatewayOutcome.TIMEOUT);

        PaymentRequest req = PaymentRequest.builder()
                .bookingId(BookingId.generate())
                .amount(Money.ofRupees(2400))
                .paymentMethod(PaymentMethod.UPI)
                .idempotencyKey(IdempotencyKey.of("TIMEOUT-KEY-1"))
                .paymentDetails("alice@okhdfc")
                .build();

        Result<PaymentResult, RailwayPaymentFailure> res = paymentService.initiatePayment(req);
        assertInstanceOf(TransientInfrastructureFailure.GatewayTimeout.class,
                ((Result.Failure<PaymentResult, RailwayPaymentFailure>) res).error());
        // Must NOT retry a charge after TIMEOUT!
        assertEquals(1, gateway.getGatewayCallCount());

        var stored = paymentRepo.findByIdempotencyKey(IdempotencyKey.of("TIMEOUT-KEY-1")).orElseThrow();
        assertEquals(PaymentStatus.UNKNOWN, stored.getStatus());

        // Retrying same request refuses to create a second charge
        Result<PaymentResult, RailwayPaymentFailure> replay = paymentService.initiatePayment(req);
        assertInstanceOf(TransientInfrastructureFailure.GatewayTimeout.class,
                ((Result.Failure<PaymentResult, RailwayPaymentFailure>) replay).error());
        assertEquals(1, gateway.getActualChargeCount());

        // Now verify/reconcile safely -> transitions UNKNOWN -> SUCCESS
        Result<PaymentResult, RailwayPaymentFailure> verified = paymentService.verifyPayment(stored.getPaymentId());
        assertInstanceOf(Result.Success.class, verified);
        assertEquals(PaymentStatus.SUCCESS, stored.getStatus());
        assertEquals(1, gateway.getActualChargeCount());
    }
}
