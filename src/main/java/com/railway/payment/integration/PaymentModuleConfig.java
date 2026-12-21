package com.railway.payment.integration;

import com.railway.config.AppConfig;
import com.railway.payment.circuitbreaker.CircuitBreaker;
import com.railway.payment.circuitbreaker.CircuitBreakerConfig;
import com.railway.payment.idempotency.IdempotencyStore;
import com.railway.payment.idempotency.InMemoryIdempotencyStore;
import com.railway.payment.outbox.DefaultOutboxPublisher;
import com.railway.payment.outbox.IdempotentEventConsumer;
import com.railway.payment.outbox.InMemoryOutboxRepository;
import com.railway.payment.outbox.OutboxRepository;
import com.railway.payment.payment.gateway.ResilientPaymentGatewayProxy;
import com.railway.payment.payment.gateway.SimulatedPaymentGateway;
import com.railway.payment.payment.processor.PaymentMethodFactory;
import com.railway.payment.payment.service.DefaultPaymentService;
import com.railway.payment.payment.service.PaymentService;
import com.railway.payment.pricing.service.DefaultFareCalculationService;
import com.railway.payment.pricing.service.DiscountService;
import com.railway.payment.pricing.service.FareCalculationService;
import com.railway.payment.pricing.service.PricingService;
import com.railway.payment.pricing.strategy.FareStrategyRegistry;
import com.railway.payment.refund.CancellationChargePolicy;
import com.railway.payment.refund.DefaultRefundService;
import com.railway.payment.refund.RefundService;
import com.railway.payment.repository.InMemoryPaymentRepository;
import com.railway.payment.repository.InMemoryRefundRepository;
import com.railway.payment.repository.PaymentRepository;
import com.railway.payment.repository.RefundRepository;
import com.railway.payment.retry.RetryExecutor;
import com.railway.payment.retry.RetryPolicy;
import com.railway.payment.saga.BookingPaymentSaga;
import com.railway.service.FareCalculator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Duration;

/**
 * Composition root wiring the complete Part 2 Pricing &amp; Payment module
 * alongside Part 1's {@link AppConfig} repositories and trains.
 */
public class PaymentModuleConfig {

    private static final Logger log = LoggerFactory.getLogger(PaymentModuleConfig.class);

    private final AppConfig part1Config;
    private final Clock clock;
    private final FareStrategyRegistry fareStrategyRegistry;
    private final DiscountService discountService;
    private final FareCalculationService fareCalculationService;
    private final PricingService pricingService;
    private final FareCalculator part1FareCalculatorAdapter;
    private final PaymentRepository paymentRepository;
    private final RefundRepository refundRepository;
    private final OutboxRepository outboxRepository;
    private final DefaultOutboxPublisher outboxPublisher;
    private final IdempotentEventConsumer auditConsumer;
    private final IdempotencyStore paymentIdempotencyStore;
    private final IdempotencyStore refundIdempotencyStore;
    private final CircuitBreaker circuitBreaker;
    private final SimulatedPaymentGateway simulatedGateway;
    private final ResilientPaymentGatewayProxy gatewayProxy;
    private final PaymentMethodFactory paymentMethodFactory;
    private final RetryExecutor retryExecutor;
    private final RefundService refundService;
    private final DefaultPaymentService paymentService;
    private final BookingPaymentSaga bookingPaymentSaga;

    public PaymentModuleConfig() {
        this(new AppConfig(), Clock.systemUTC());
    }

    public PaymentModuleConfig(AppConfig part1Config, Clock clock) {
        this.part1Config = part1Config;
        this.clock = clock;

        this.fareStrategyRegistry = FareStrategyRegistry.defaultRegistry();
        this.discountService = new DiscountService();
        this.fareCalculationService = new DefaultFareCalculationService(fareStrategyRegistry, discountService);
        this.pricingService = new PricingService.DefaultPricingService(fareCalculationService, discountService);
        this.part1FareCalculatorAdapter = new Part1FareCalculatorAdapter(fareCalculationService);

        this.paymentRepository = new InMemoryPaymentRepository();
        this.refundRepository = new InMemoryRefundRepository();
        this.outboxRepository = new InMemoryOutboxRepository();
        this.outboxPublisher = new DefaultOutboxPublisher(outboxRepository, clock, 3);
        this.auditConsumer = new IdempotentEventConsumer(event ->
                log.debug("Audit consumed outbox event {} [{}] agg={}",
                        event.eventId(), event.eventType(), event.aggregateId()));
        this.outboxPublisher.subscribe(auditConsumer);

        this.paymentIdempotencyStore = new InMemoryIdempotencyStore();
        this.refundIdempotencyStore = new InMemoryIdempotencyStore();
        this.circuitBreaker = new CircuitBreaker(
                "railway-payment-gateway",
                new CircuitBreakerConfig(3, Duration.ofSeconds(5), 2),
                clock
        );
        this.simulatedGateway = new SimulatedPaymentGateway(clock);
        this.gatewayProxy = new ResilientPaymentGatewayProxy(simulatedGateway, circuitBreaker);
        this.paymentMethodFactory = PaymentMethodFactory.defaultFactory();
        this.retryExecutor = new RetryExecutor(RetryPolicy.builder()
                .maxAttempts(3)
                .initialDelay(Duration.ofMillis(20))
                .backoffMultiplier(2.0)
                .maxDelay(Duration.ofMillis(200))
                .jitterFactor(0.2)
                .totalRetryBudget(Duration.ofMillis(500))
                .build());

        this.refundService = new DefaultRefundService(
                paymentRepository,
                refundRepository,
                gatewayProxy,
                refundIdempotencyStore,
                outboxPublisher,
                CancellationChargePolicy.standardRailwayPolicy(),
                clock
        );
        this.paymentService = new DefaultPaymentService(
                paymentRepository,
                gatewayProxy,
                paymentMethodFactory,
                paymentIdempotencyStore,
                retryExecutor,
                outboxPublisher,
                refundService,
                clock
        );
        this.bookingPaymentSaga = new BookingPaymentSaga(
                paymentService,
                part1Config.getSeatAllocator(),
                part1Config.getBookingRepository(),
                outboxPublisher
        );
    }

    public AppConfig getPart1Config() { return part1Config; }
    public Clock getClock() { return clock; }
    public FareStrategyRegistry getFareStrategyRegistry() { return fareStrategyRegistry; }
    public DiscountService getDiscountService() { return discountService; }
    public FareCalculationService getFareCalculationService() { return fareCalculationService; }
    public PricingService getPricingService() { return pricingService; }
    public FareCalculator getPart1FareCalculatorAdapter() { return part1FareCalculatorAdapter; }
    public PaymentRepository getPaymentRepository() { return paymentRepository; }
    public RefundRepository getRefundRepository() { return refundRepository; }
    public OutboxRepository getOutboxRepository() { return outboxRepository; }
    public DefaultOutboxPublisher getOutboxPublisher() { return outboxPublisher; }
    public IdempotentEventConsumer getAuditConsumer() { return auditConsumer; }
    public CircuitBreaker getCircuitBreaker() { return circuitBreaker; }
    public SimulatedPaymentGateway getSimulatedGateway() { return simulatedGateway; }
    public ResilientPaymentGatewayProxy getGatewayProxy() { return gatewayProxy; }
    public PaymentMethodFactory getPaymentMethodFactory() { return paymentMethodFactory; }
    public RetryExecutor getRetryExecutor() { return retryExecutor; }
    public RefundService getRefundService() { return refundService; }
    public PaymentService getPaymentService() { return paymentService; }
    public BookingPaymentSaga getBookingPaymentSaga() { return bookingPaymentSaga; }
}
