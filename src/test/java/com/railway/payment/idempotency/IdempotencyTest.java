package com.railway.payment.idempotency;

import com.railway.domain.identifier.BookingId;
import com.railway.domain.valueobject.Money;
import com.railway.payment.circuitbreaker.CircuitBreaker;
import com.railway.payment.circuitbreaker.CircuitBreakerConfig;
import com.railway.payment.domain.enums.PaymentMethod;
import com.railway.payment.domain.valueobject.IdempotencyKey;
import com.railway.payment.domain.valueobject.PaymentRequest;
import com.railway.payment.domain.valueobject.PaymentResult;
import com.railway.payment.failure.BusinessFailure;
import com.railway.payment.failure.RailwayPaymentFailure;
import com.railway.payment.failure.Result;
import com.railway.payment.outbox.DefaultOutboxPublisher;
import com.railway.payment.outbox.InMemoryOutboxRepository;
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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;

class IdempotencyTest {

    private SimulatedPaymentGateway gateway;
    private DefaultPaymentService paymentService;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.systemUTC();
        gateway = new SimulatedPaymentGateway(clock);
        InMemoryPaymentRepository paymentRepo = new InMemoryPaymentRepository();
        InMemoryRefundRepository refundRepo = new InMemoryRefundRepository();
        DefaultOutboxPublisher outbox = new DefaultOutboxPublisher(new InMemoryOutboxRepository(), clock, 3);
        ResilientPaymentGatewayProxy proxy = new ResilientPaymentGatewayProxy(
                gateway, new CircuitBreaker("idemp-gw", CircuitBreakerConfig.defaults(), clock));
        DefaultRefundService refundService = new DefaultRefundService(
                paymentRepo, refundRepo, proxy, new InMemoryIdempotencyStore(),
                outbox, CancellationChargePolicy.standardRailwayPolicy(), clock);
        paymentService = new DefaultPaymentService(
                paymentRepo, proxy, PaymentMethodFactory.defaultFactory(),
                new InMemoryIdempotencyStore(), new RetryExecutor(RetryPolicy.noRetry()),
                outbox, refundService, clock);
    }

    @Test
    void repeatedIdenticalRequestsReturnCachedResultWithZeroDuplicateCharges() {
        IdempotencyKey key = IdempotencyKey.of("PAY-REQ-101");
        PaymentRequest req = PaymentRequest.builder()
                .bookingId(BookingId.of("BKG-101"))
                .amount(Money.ofRupees(1800))
                .paymentMethod(PaymentMethod.UPI)
                .idempotencyKey(key)
                .paymentDetails("rohan@okicici")
                .build();

        PaymentResult first = ((Result.Success<PaymentResult, RailwayPaymentFailure>)
                paymentService.initiatePayment(req)).value();
        PaymentResult second = ((Result.Success<PaymentResult, RailwayPaymentFailure>)
                paymentService.initiatePayment(req)).value();

        assertFalse(first.idempotentReplay());
        assertTrue(second.idempotentReplay());
        assertEquals(first.payment().getPaymentId(), second.payment().getPaymentId());
        assertEquals(first.payment().getTransactionReference(), second.payment().getTransactionReference());
        assertEquals(1, gateway.getActualChargeCount());
    }

    @Test
    void rejectsSameIdempotencyKeyWithDifferentPayload() {
        IdempotencyKey key = IdempotencyKey.of("PAY-REQ-COLLISION");
        PaymentRequest req1 = PaymentRequest.builder()
                .bookingId(BookingId.of("BKG-A"))
                .amount(Money.ofRupees(1000))
                .paymentMethod(PaymentMethod.UPI)
                .idempotencyKey(key)
                .paymentDetails("alice@oksbi")
                .build();
        PaymentRequest req2 = PaymentRequest.builder()
                .bookingId(BookingId.of("BKG-A"))
                .amount(Money.ofRupees(2500)) // different amount!
                .paymentMethod(PaymentMethod.UPI)
                .idempotencyKey(key)
                .paymentDetails("alice@oksbi")
                .build();

        assertInstanceOf(Result.Success.class, paymentService.initiatePayment(req1));
        Result<PaymentResult, RailwayPaymentFailure> conflict = paymentService.initiatePayment(req2);
        assertInstanceOf(BusinessFailure.IdempotencyConflict.class,
                ((Result.Failure<PaymentResult, RailwayPaymentFailure>) conflict).error());
        assertEquals(1, gateway.getActualChargeCount());
    }

    @Test
    void concurrentDuplicateRequestsCreateExactlyOneCharge() throws Exception {
        int threads = 12;
        IdempotencyKey key = IdempotencyKey.of("CONCURRENT-KEY-999");
        PaymentRequest req = PaymentRequest.builder()
                .bookingId(BookingId.of("BKG-CONC"))
                .amount(Money.ofRupees(3200))
                .paymentMethod(PaymentMethod.CREDIT_CARD)
                .idempotencyKey(key)
                .paymentDetails("VISA-4242")
                .build();

        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Future<Result<PaymentResult, RailwayPaymentFailure>>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                go.await();
                return paymentService.initiatePayment(req);
            }));
        }

        ready.await();
        go.countDown();

        String firstPaymentId = null;
        for (Future<Result<PaymentResult, RailwayPaymentFailure>> f : futures) {
            Result<PaymentResult, RailwayPaymentFailure> r = f.get();
            assertInstanceOf(Result.Success.class, r);
            String pid = ((Result.Success<PaymentResult, RailwayPaymentFailure>) r)
                    .value().payment().getPaymentId().value();
            if (firstPaymentId == null) {
                firstPaymentId = pid;
            } else {
                assertEquals(firstPaymentId, pid);
            }
        }
        pool.shutdown();

        assertEquals(1, gateway.getActualChargeCount());
        assertEquals(1, paymentService.getTransactionHistory().size());
    }
}
