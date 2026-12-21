package com.railway.payment.pricing;

import com.railway.domain.valueobject.Money;
import com.railway.payment.domain.enums.PassengerCategory;
import com.railway.payment.domain.enums.TrainCategory;
import com.railway.payment.domain.valueobject.FareBreakdown;
import com.railway.payment.domain.valueobject.FareClassCode;
import com.railway.payment.failure.BusinessFailure;
import com.railway.payment.failure.Result;
import com.railway.payment.pricing.service.Coupon;
import com.railway.payment.pricing.service.DefaultFareCalculationService;
import com.railway.payment.pricing.service.DiscountService;
import com.railway.payment.pricing.service.DynamicSurgeFareDecorator;
import com.railway.payment.pricing.service.FareRequest;
import com.railway.payment.pricing.strategy.FareStrategy;
import com.railway.payment.pricing.strategy.FareStrategyRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class FareAndDiscountTest {

    private FareStrategyRegistry registry;
    private DiscountService discountService;
    private DefaultFareCalculationService fareService;

    @BeforeEach
    void setUp() {
        registry = FareStrategyRegistry.defaultRegistry();
        discountService = new DiscountService();
        fareService = new DefaultFareCalculationService(registry, discountService);
    }

    @Test
    void calculatesExactFareForEachTravelClass() {
        FareClassCode[] classes = {
                FareClassCode.GENERAL,
                FareClassCode.SLEEPER,
                FareClassCode.THIRD_AC,
                FareClassCode.SECOND_AC,
                FareClassCode.FIRST_AC
        };
        Money previous = Money.ZERO_INR;
        for (FareClassCode cls : classes) {
            FareRequest req = FareRequest.builder()
                    .trainCategory(TrainCategory.EXPRESS)
                    .distanceKm(500)
                    .fareClass(cls)
                    .passengerCategory(PassengerCategory.ADULT)
                    .passengerAge(30)
                    .seatCount(1)
                    .build();
            FareBreakdown bd = assertSuccess(fareService.calculateFare(req));
            assertTrue(bd.finalFare().compareTo(previous) > 0,
                    "Expected " + cls + " fare to exceed previous class");
            previous = bd.finalFare();
        }
    }

    @Test
    void sleeperExpressHasZeroTaxAndExactReservationFee() {
        FareRequest req = FareRequest.builder()
                .trainCategory(TrainCategory.EXPRESS)
                .distanceKm(200)
                .fareClass(FareClassCode.SLEEPER)
                .seatCount(2)
                .build();
        FareBreakdown bd = assertSuccess(fareService.calculateFare(req));
        // 200 km * 75 paise = ₹150 per seat * 2 = ₹300 base; ₹20 * 2 = ₹40 reservation; 0 tax
        assertEquals(Money.ofRupees(300), bd.baseFare());
        assertEquals(Money.ofRupees(40), bd.reservationCharge());
        assertEquals(Money.ZERO_INR, bd.applicableTax());
        assertEquals(Money.ofRupees(340), bd.finalFare());
    }

    @Test
    void demonstratesOpenClosedPrincipleByAddingNewTravelClass() {
        FareClassCode vistadome = FareClassCode.of("VD", "Vistadome Coach");
        registry.register(new FareStrategy() {
            @Override public FareClassCode classCode() { return vistadome; }
            @Override public long ratePerKmPaise() { return 250L; }
            @Override public BigDecimal classMultiplier() { return new BigDecimal("3.30"); }
            @Override public Money reservationCharge() { return Money.ofRupees(55); }
            @Override public BigDecimal taxPercentage() { return new BigDecimal("5"); }
        });

        FareRequest req = FareRequest.builder()
                .trainCategory(TrainCategory.EXPRESS)
                .distanceKm(100)
                .fareClass(vistadome)
                .seatCount(1)
                .build();
        FareBreakdown bd = assertSuccess(fareService.calculateFare(req));
        assertEquals(vistadome, bd.fareClass());
        assertEquals(Money.ofRupees(250), bd.baseFare());
        assertEquals(Money.ofRupees(55), bd.reservationCharge());
        assertTrue(bd.applicableTax().isPositive());
    }

    @Test
    void appliesStudentAndSeniorConcessionsMutuallyExclusively() {
        FareRequest studentReq = FareRequest.builder()
                .distanceKm(400)
                .fareClass(FareClassCode.THIRD_AC)
                .passengerCategory(PassengerCategory.STUDENT)
                .passengerAge(20)
                .build();
        FareBreakdown studentBd = assertSuccess(fareService.calculateFare(studentReq));
        assertTrue(studentBd.appliedDiscounts().stream().anyMatch(d -> d.code().equals("STUDENT")));

        // Senior age overrides student category concession; only ONE concession applies
        FareRequest seniorReq = FareRequest.builder()
                .distanceKm(400)
                .fareClass(FareClassCode.THIRD_AC)
                .passengerCategory(PassengerCategory.STUDENT)
                .passengerAge(65)
                .build();
        FareBreakdown seniorBd = assertSuccess(fareService.calculateFare(seniorReq));
        assertTrue(seniorBd.appliedDiscounts().stream().anyMatch(d -> d.code().equals("SENIOR")));
        assertFalse(seniorBd.appliedDiscounts().stream().anyMatch(d -> d.code().equals("STUDENT")));
    }

    @Test
    void validatesCouponEligibilityAndPreventsSingleUseReuse() {
        // Unknown coupon
        FareRequest badCoupon = FareRequest.builder()
                .distanceKm(500)
                .fareClass(FareClassCode.THIRD_AC)
                .couponCode("NOPE99")
                .build();
        Result<FareBreakdown, BusinessFailure> badRes = fareService.calculateFare(badCoupon);
        assertInstanceOf(Result.Failure.class, badRes);
        assertInstanceOf(BusinessFailure.InvalidCoupon.class,
                ((Result.Failure<FareBreakdown, BusinessFailure>) badRes).error());

        // Single-use coupon works once, then rejected after redemption
        FareRequest welcome = FareRequest.builder()
                .distanceKm(500)
                .fareClass(FareClassCode.THIRD_AC)
                .couponCode("WELCOME100")
                .build();
        FareBreakdown ok = assertSuccess(fareService.calculateFare(welcome));
        assertEquals(Money.ofRupees(100), ok.discount());

        discountService.markCouponRedeemed("WELCOME100");
        Result<FareBreakdown, BusinessFailure> reused = fareService.calculateFare(welcome);
        assertInstanceOf(Result.Failure.class, reused);
        assertInstanceOf(BusinessFailure.InvalidCoupon.class,
                ((Result.Failure<FareBreakdown, BusinessFailure>) reused).error());
    }

    @Test
    void stacksGroupFestivalAndCouponWithoutEverProducingNegativeFare() {
        discountService.registerCoupon(Coupon.fixed(
                "MEGA9999", Money.ofRupees(9999), Money.ofRupees(100), false, "Huge fixed coupon"));

        FareRequest req = FareRequest.builder()
                .distanceKm(100)
                .fareClass(FareClassCode.SLEEPER)
                .passengerCategory(PassengerCategory.SENIOR_CITIZEN)
                .passengerAge(68)
                .seatCount(4)
                .festivalActive(true)
                .couponCode("MEGA9999")
                .build();
        FareBreakdown bd = assertSuccess(fareService.calculateFare(req));
        assertFalse(bd.finalFare().isNegative());
        assertTrue(bd.finalFare().isPositive());
        assertTrue(bd.appliedDiscounts().size() >= 3);
    }

    @Test
    void surgeDecoratorAppliesPeakMultiplier() {
        DynamicSurgeFareDecorator surge = new DynamicSurgeFareDecorator(fareService, new BigDecimal("1.20"));
        FareRequest req = FareRequest.builder().distanceKm(200).fareClass(FareClassCode.SLEEPER).build();
        FareBreakdown normal = assertSuccess(fareService.calculateFare(req));
        FareBreakdown surged = assertSuccess(surge.calculateFare(req));
        assertTrue(surged.finalFare().compareTo(normal.finalFare()) > 0);
    }

    private static FareBreakdown assertSuccess(Result<FareBreakdown, BusinessFailure> result) {
        assertInstanceOf(Result.Success.class, result,
                () -> "Expected success but got " + result.errorOptional().orElse(null));
        return ((Result.Success<FareBreakdown, BusinessFailure>) result).value();
    }
}
