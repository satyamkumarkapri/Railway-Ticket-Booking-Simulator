package com.railway.payment.pricing.service;

import com.railway.domain.enums.TravelClass;
import com.railway.domain.model.Passenger;
import com.railway.domain.model.Train;
import com.railway.payment.domain.valueobject.FareBreakdown;
import com.railway.payment.failure.BusinessFailure;
import com.railway.payment.failure.Result;

/**
 * Stable contract for railway fare calculation (reused by Part 1 adapter and Part 3).
 */
public interface FareCalculationService {

    /**
     * Calculates a complete itemized {@link FareBreakdown}.
     * Returns {@link Result.Failure} with {@link BusinessFailure.InvalidCoupon} if an explicit coupon is invalid.
     */
    Result<FareBreakdown, BusinessFailure> calculateFare(FareRequest request);

    /**
     * Convenience overload accepting Part 1's domain objects directly.
     */
    Result<FareBreakdown, BusinessFailure> calculateFare(Train train,
                                                         TravelClass travelClass,
                                                         Passenger passenger,
                                                         int seatCount,
                                                         String couponCode,
                                                         boolean festivalActive);
}
