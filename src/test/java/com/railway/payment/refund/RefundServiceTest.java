package com.railway.payment.refund;

import com.railway.domain.identifier.BookingId;
import com.railway.domain.valueobject.Money;
import com.railway.payment.circuitbreaker.CircuitBreaker;
import com.railway.payment.circuitbreaker.CircuitBreakerConfig;
import com.railway.payment.domain.enums.PaymentMethod;
import com.railway.payment.domain.enums.PaymentStatus;
import com.railway.payment.domain.enums.RefundStatus;
import com.railway.payment.domain.model.Payment;
import com.railway.payment.domain.model.Refund;
import com.railway.payment.domain.valueobject.IdempotencyKey;
import com.railway.payment.domain.valueobject.PaymentRequest;
import com.railway.payment.domain.valueobject.PaymentResult;
import com.railway.payment.domain.valueobject.RefundRequest;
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
import com.railway.payment.repository.InMemoryPaymentRepository;
import com.railway.payment.repository.InMemoryRefundRepository;
import com.railway.payment.retry.RetryExecutor;
import com.railway.payment.retry.RetryPolicy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;

import static org.junit.jupiter.api.Assertions.*;

class RefundServiceTest {

    private SimulatedPaymentGateway gateway;
    private DefaultPaymentService paymentService;
    private DefaultRefundService refundService;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.systemUTC();
        gateway = new SimulatedPaymentGateway(clock);
        InMemoryPaymentRepository paymentRepo = new InMemoryPaymentRepository();
        InMemoryRefundRepository refundRepo = new InMemoryRefundRepository();
        DefaultOutboxPublisher outbox = new DefaultOutboxPublisher(new InMemoryOutboxRepository(), clock, 3);
        ResilientPaymentGatewayProxy proxy = new ResilientPaymentGatewayProxy(
                gateway, new CircuitBreaker("refund-gw", CircuitBreakerConfig.defaults(), clock));
        refundService = new DefaultRefundService(
                paymentRepo, refundRepo, proxy, new InMemoryIdempotencyStore(),
                outbox, CancellationChargePolicy.standardRailwayPolicy(), clock);
        paymentService = new DefaultPaymentService(
                paymentRepo, proxy, PaymentMethodFactory.defaultFactory(),
                new InMemoryIdempotencyStore(), new RetryExecutor(RetryPolicy.noRetry()),
                outbox, refundService, clock);
    }

    private Payment capturePayment(Money amount) {
        PaymentRequest req = PaymentRequest.builder()
                .bookingId(BookingId.generate())
                .amount(amount)
                .paymentMethod(PaymentMethod.UPI)
                .paymentDetails("pax@okaxis")
                .build();
        return ((Result.Success<PaymentResult, RailwayPaymentFailure>)
                paymentService.initiatePayment(req)).value().payment();
    }

    @Test
    void processesFullRefundWithStandardCancellationCharge() {
        Payment p = capturePayment(Money.ofRupees(2000));
        RefundRequest req = RefundRequest.builder()
                .paymentId(p.getPaymentId())
                .requestedAmount(Money.ofRupees(2000))
                .idempotencyKey(IdempotencyKey.of("RFD-FULL-1"))
                .hoursBeforeDeparture(72) // 10% fee = ₹200
                .build();

        Refund refund = ((Result.Success<Refund, RailwayPaymentFailure>)
                refundService.processRefund(req)).value();

        assertEquals(RefundStatus.SUCCESS, refund.getStatus());
        assertEquals(Money.ofRupees(200), refund.getCancellationCharge());
        assertEquals(Money.ofRupees(1800), refund.getNetRefundAmount());
        assertEquals(PaymentStatus.REFUNDED, p.getStatus());
        assertEquals(Money.ZERO_INR, p.getRemainingRefundableAmount());
    }

    @Test
    void enforcesPartialRefundsAndCumulativeAmountLimit() {
        Payment p = capturePayment(Money.ofRupees(1000));

        RefundRequest r1 = RefundRequest.builder()
                .paymentId(p.getPaymentId())
                .requestedAmount(Money.ofRupees(400))
                .idempotencyKey(IdempotencyKey.of("RFD-P1"))
                .partial(true)
                .hoursBeforeDeparture(72)
                .build();
        assertTrue(refundService.processRefund(r1).isSuccess());
        assertEquals(PaymentStatus.SUCCESS, p.getStatus());
        assertEquals(Money.ofRupees(600), p.getRemainingRefundableAmount());

        // Attempt refunding more than remaining ₹600
        RefundRequest over = RefundRequest.builder()
                .paymentId(p.getPaymentId())
                .requestedAmount(Money.ofRupees(700))
                .idempotencyKey(IdempotencyKey.of("RFD-OVER"))
                .partial(true)
                .hoursBeforeDeparture(72)
                .build();
        Result<Refund, RailwayPaymentFailure> overRes = refundService.processRefund(over);
        assertInstanceOf(BusinessFailure.RefundLimitExceeded.class,
                ((Result.Failure<Refund, RailwayPaymentFailure>) overRes).error());

        // Refund exact remaining ₹600 -> payment transitions to REFUNDED
        RefundRequest r2 = RefundRequest.builder()
                .paymentId(p.getPaymentId())
                .requestedAmount(Money.ofRupees(600))
                .idempotencyKey(IdempotencyKey.of("RFD-P2"))
                .partial(true)
                .hoursBeforeDeparture(24) // 25% fee = ₹150
                .build();
        Refund refund2 = ((Result.Success<Refund, RailwayPaymentFailure>)
                refundService.processRefund(r2)).value();
        assertEquals(Money.ofRupees(150), refund2.getCancellationCharge());
        assertEquals(Money.ofRupees(450), refund2.getNetRefundAmount());
        assertEquals(PaymentStatus.REFUNDED, p.getStatus());
        assertEquals(2, refundService.getRefundHistoryForPayment(p.getPaymentId()).size());
    }

    @Test
    void preventsDuplicateRefundAndHandlesRefundTimeoutReconciliation() {
        Payment p = capturePayment(Money.ofRupees(1500));
        RefundRequest dupReq = RefundRequest.builder()
                .paymentId(p.getPaymentId())
                .requestedAmount(Money.ofRupees(500))
                .idempotencyKey(IdempotencyKey.of("RFD-DUP-KEY"))
                .partial(true)
                .hoursBeforeDeparture(48)
                .build();

        Refund first = ((Result.Success<Refund, RailwayPaymentFailure>)
                refundService.processRefund(dupReq)).value();
        Refund second = ((Result.Success<Refund, RailwayPaymentFailure>)
                refundService.processRefund(dupReq)).value();
        assertEquals(first.getRefundId(), second.getRefundId());
        assertEquals(1, gateway.getActualRefundCount());

        // Timeout refund -> UNKNOWN -> reconcile
        gateway.enqueueRefundOutcome(GatewayOutcome.TIMEOUT);
        RefundRequest timeoutReq = RefundRequest.builder()
                .paymentId(p.getPaymentId())
                .requestedAmount(Money.ofRupees(1000))
                .idempotencyKey(IdempotencyKey.of("RFD-TMO"))
                .hoursBeforeDeparture(48)
                .build();
        Result<Refund, RailwayPaymentFailure> tmoRes = refundService.processRefund(timeoutReq);
        assertInstanceOf(TransientInfrastructureFailure.GatewayTimeout.class,
                ((Result.Failure<Refund, RailwayPaymentFailure>) tmoRes).error());

        Refund pending = refundService.getRefundHistoryForPayment(p.getPaymentId()).stream()
                .filter(r -> r.getStatus() == RefundStatus.UNKNOWN)
                .findFirst().orElseThrow();
        Refund reconciled = ((Result.Success<Refund, RailwayPaymentFailure>)
                refundService.reconcileRefund(pending.getRefundId())).value();
        assertEquals(RefundStatus.SUCCESS, reconciled.getStatus());
        assertEquals(PaymentStatus.REFUNDED, p.getStatus());
    }
}
