package com.railway.payment.pricing.service;

import com.railway.domain.enums.TravelClass;
import com.railway.domain.model.Passenger;
import com.railway.domain.model.Train;
import com.railway.payment.domain.valueobject.FareBreakdown;
import com.railway.payment.failure.BusinessFailure;
import com.railway.payment.failure.Result;
import com.railway.validation.Contract;

/**
 * High-level stable pricing facade for Part 1 & Part 3 integration.
 */
public interface PricingService {

    Result<FareBreakdown, BusinessFailure> quoteFare(FareRequest request);

    Result<FareBreakdown, BusinessFailure> quoteForBooking(Train train,
                                                           TravelClass travelClass,
                                                           Passenger passenger,
                                                           int seatCount,
                                                           String couponCode,
                                                           boolean festivalActive);

    void registerCoupon(Coupon coupon);

    void confirmCouponUsed(String couponCode);

    /**
     * Default implementation delegating to {@link FareCalculationService} and {@link DiscountService}.
     */
    final class DefaultPricingService implements PricingService {

        private final FareCalculationService fareCalculationService;
        private final DiscountService discountService;

        public DefaultPricingService(FareCalculationService fareCalculationService,
                                     DiscountService discountService) {
            this.fareCalculationService = Contract.requireNonNull(fareCalculationService, "fareCalculationService");
            this.discountService = Contract.requireNonNull(discountService, "discountService");
        }

        @Override
        public Result<FareBreakdown, BusinessFailure> quoteFare(FareRequest request) {
            return fareCalculationService.calculateFare(request);
        }

        @Override
        public Result<FareBreakdown, BusinessFailure> quoteForBooking(Train train,
                                                                      TravelClass travelClass,
                                                                      Passenger passenger,
                                                                      int seatCount,
                                                                      String couponCode,
                                                                      boolean festivalActive) {
            return fareCalculationService.calculateFare(
                    train, travelClass, passenger, seatCount, couponCode, festivalActive);
        }

        @Override
        public void registerCoupon(Coupon coupon) {
            discountService.registerCoupon(coupon);
        }

        @Override
        public void confirmCouponUsed(String couponCode) {
            discountService.markCouponRedeemed(couponCode);
        }
    }
}
