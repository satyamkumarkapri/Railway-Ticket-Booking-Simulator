package com.railway.payment.payment;

import com.railway.domain.identifier.BookingId;
import com.railway.domain.valueobject.Money;
import com.railway.payment.domain.enums.PaymentMethod;
import com.railway.payment.domain.valueobject.PaymentRequest;
import com.railway.payment.domain.valueobject.PaymentResult;
import com.railway.payment.domain.valueobject.TransactionReference;
import com.railway.payment.failure.RailwayPaymentFailure;
import com.railway.payment.failure.Result;
import com.railway.payment.idempotency.InMemoryIdempotencyStore;
import com.railway.payment.outbox.DefaultOutboxPublisher;
import com.railway.payment.outbox.InMemoryOutboxRepository;
import com.railway.payment.payment.gateway.GatewayChargeRequest;
import com.railway.payment.payment.gateway.GatewayChargeResponse;
import com.railway.payment.payment.gateway.GatewayOutcome;
import com.railway.payment.payment.gateway.PaymentGateway;
import com.railway.payment.payment.processor.PaymentMethodFactory;
import com.railway.payment.payment.service.DefaultPaymentService;
import com.railway.payment.refund.CancellationChargePolicy;
import com.railway.payment.refund.DefaultRefundService;
import com.railway.payment.repository.InMemoryPaymentRepository;
import com.railway.payment.repository.InMemoryRefundRepository;
import com.railway.payment.retry.RetryExecutor;
import com.railway.payment.retry.RetryPolicy;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PaymentGatewayMockTest {

    @Test
    void chargesMockedGatewayExactlyOnceAndVerifiesInteraction() {
        PaymentGateway mockedGateway = mock(PaymentGateway.class);
        when(mockedGateway.charge(any(GatewayChargeRequest.class))).thenReturn(
                new GatewayChargeResponse(
                        GatewayOutcome.SUCCESS,
                        TransactionReference.of("MOCK-TX-1"),
                        "Approved",
                        Instant.now()));

        Clock clock = Clock.systemUTC();
        InMemoryPaymentRepository pRepo = new InMemoryPaymentRepository();
        DefaultOutboxPublisher outbox = new DefaultOutboxPublisher(new InMemoryOutboxRepository(), clock, 3);
        DefaultRefundService rSvc = new DefaultRefundService(
                pRepo, new InMemoryRefundRepository(), mockedGateway,
                new InMemoryIdempotencyStore(), outbox, CancellationChargePolicy.standardRailwayPolicy(), clock);
        DefaultPaymentService pSvc = new DefaultPaymentService(
                pRepo, mockedGateway, PaymentMethodFactory.defaultFactory(),
                new InMemoryIdempotencyStore(), new RetryExecutor(RetryPolicy.noRetry()),
                outbox, rSvc, clock);

        PaymentRequest req = PaymentRequest.builder()
                .bookingId(BookingId.of("BKG-MOCK"))
                .amount(Money.ofRupees(900))
                .paymentMethod(PaymentMethod.WALLET)
                .paymentDetails("PAYTM")
                .build();
        Result<PaymentResult, RailwayPaymentFailure> res = pSvc.initiatePayment(req);
        assertTrue(res.isSuccess());
        verify(mockedGateway, times(1)).charge(any(GatewayChargeRequest.class));
    }
}
