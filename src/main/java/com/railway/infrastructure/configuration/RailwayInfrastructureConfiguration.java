package com.railway.infrastructure.configuration;

import com.railway.allocator.PreferenceBasedSeatAllocator;
import com.railway.allocator.SeatAllocator;
import com.railway.payment.circuitbreaker.CircuitBreaker;
import com.railway.payment.circuitbreaker.CircuitBreakerConfig;
import com.railway.payment.idempotency.IdempotencyStore;
import com.railway.payment.integration.Part1FareCalculatorAdapter;
import com.railway.payment.outbox.OutboxPublisher;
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
import com.railway.payment.repository.PaymentRepository;
import com.railway.payment.repository.RefundRepository;
import com.railway.payment.retry.RetryExecutor;
import com.railway.payment.retry.RetryPolicy;
import com.railway.payment.saga.BookingPaymentSaga;
import com.railway.repository.BookingRepository;
import com.railway.repository.PassengerRepository;
import com.railway.repository.TrainRepository;
import com.railway.service.BookingService;
import com.railway.service.DefaultPnrGenerator;
import com.railway.service.FareCalculator;
import com.railway.service.PassengerService;
import com.railway.service.PnrGenerator;
import com.railway.service.TrainService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.Duration;

/**
 * Dependency injection root connecting Part 1 (Domain &amp; Booking) and Part 2 (Pricing &amp; Payment)
 * onto Part 3's PostgreSQL-backed repositories, durable outbox, and idempotency store.
 * <p>
 * Domain and service layers depend exclusively on repository/port abstractions;
 * JPA/Hibernate adapters are injected inward without modifying Part 1 or Part 2.
 */
@Configuration
public class RailwayInfrastructureConfiguration {

    @Bean
    public Clock systemClock() {
        return Clock.systemUTC();
    }

    @Bean
    public SeatAllocator seatAllocator() {
        return new PreferenceBasedSeatAllocator();
    }

    @Bean
    public PnrGenerator pnrGenerator(BookingRepository bookingRepository) {
        return new DefaultPnrGenerator(bookingRepository);
    }

    @Bean
    public FareStrategyRegistry fareStrategyRegistry() {
        return FareStrategyRegistry.defaultRegistry();
    }

    @Bean
    public DiscountService discountService() {
        return new DiscountService();
    }

    @Bean
    public FareCalculationService fareCalculationService(FareStrategyRegistry registry,
                                                         DiscountService discountService) {
        return new DefaultFareCalculationService(registry, discountService);
    }

    @Bean
    public PricingService pricingService(FareCalculationService fareCalculationService,
                                         DiscountService discountService) {
        return new PricingService.DefaultPricingService(fareCalculationService, discountService);
    }

    @Bean
    public FareCalculator fareCalculator(FareCalculationService fareCalculationService) {
        return new Part1FareCalculatorAdapter(fareCalculationService);
    }

    @Bean
    public TrainService trainService(TrainRepository trainRepository, SeatAllocator seatAllocator) {
        return new TrainService(trainRepository, seatAllocator);
    }

    @Bean
    public PassengerService passengerService(PassengerRepository passengerRepository) {
        return new PassengerService(passengerRepository);
    }

    @Bean
    public BookingService bookingService(TrainRepository trainRepository,
                                         BookingRepository bookingRepository,
                                         SeatAllocator seatAllocator,
                                         PnrGenerator pnrGenerator,
                                         FareCalculator fareCalculator) {
        return new BookingService(trainRepository, bookingRepository, seatAllocator, pnrGenerator, fareCalculator);
    }

    @Bean
    public CircuitBreaker paymentCircuitBreaker(Clock clock) {
        return new CircuitBreaker(
                "railway-payment-gateway",
                new CircuitBreakerConfig(3, Duration.ofSeconds(5), 2),
                clock
        );
    }

    @Bean
    public SimulatedPaymentGateway simulatedPaymentGateway(Clock clock) {
        return new SimulatedPaymentGateway(clock);
    }

    @Bean
    public ResilientPaymentGatewayProxy resilientPaymentGatewayProxy(SimulatedPaymentGateway simulatedGateway,
                                                                     CircuitBreaker circuitBreaker) {
        return new ResilientPaymentGatewayProxy(simulatedGateway, circuitBreaker);
    }

    @Bean
    public PaymentMethodFactory paymentMethodFactory() {
        return PaymentMethodFactory.defaultFactory();
    }

    @Bean
    public RetryExecutor retryExecutor() {
        return new RetryExecutor(RetryPolicy.builder()
                .maxAttempts(3)
                .initialDelay(Duration.ofMillis(20))
                .backoffMultiplier(2.0)
                .maxDelay(Duration.ofMillis(200))
                .jitterFactor(0.2)
                .totalRetryBudget(Duration.ofMillis(500))
                .build());
    }

    @Bean
    public RefundService refundService(PaymentRepository paymentRepository,
                                       RefundRepository refundRepository,
                                       ResilientPaymentGatewayProxy gatewayProxy,
                                       IdempotencyStore idempotencyStore,
                                       OutboxPublisher outboxPublisher,
                                       Clock clock) {
        return new DefaultRefundService(
                paymentRepository,
                refundRepository,
                gatewayProxy,
                idempotencyStore,
                outboxPublisher,
                CancellationChargePolicy.standardRailwayPolicy(),
                clock
        );
    }

    @Bean
    public PaymentService paymentService(PaymentRepository paymentRepository,
                                         ResilientPaymentGatewayProxy gatewayProxy,
                                         PaymentMethodFactory paymentMethodFactory,
                                         IdempotencyStore idempotencyStore,
                                         RetryExecutor retryExecutor,
                                         OutboxPublisher outboxPublisher,
                                         RefundService refundService,
                                         Clock clock) {
        return new DefaultPaymentService(
                paymentRepository,
                gatewayProxy,
                paymentMethodFactory,
                idempotencyStore,
                retryExecutor,
                outboxPublisher,
                refundService,
                clock
        );
    }

    @Bean
    public BookingPaymentSaga bookingPaymentSaga(PaymentService paymentService,
                                                 SeatAllocator seatAllocator,
                                                 BookingRepository bookingRepository,
                                                 OutboxPublisher outboxPublisher) {
        return new BookingPaymentSaga(paymentService, seatAllocator, bookingRepository, outboxPublisher);
    }
}
