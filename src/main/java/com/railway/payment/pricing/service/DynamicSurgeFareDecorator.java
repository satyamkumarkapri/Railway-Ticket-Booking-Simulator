package com.railway.payment.pricing.service;

import com.railway.domain.enums.TravelClass;
import com.railway.domain.model.Passenger;
import com.railway.domain.model.Train;
import com.railway.domain.valueobject.Money;
import com.railway.payment.domain.valueobject.FareBreakdown;
import com.railway.payment.domain.valueobject.MoneyMath;
import com.railway.payment.failure.BusinessFailure;
import com.railway.payment.failure.Result;
import com.railway.validation.Contract;

import java.math.BigDecimal;

/**
 * Decorator Pattern example adding optional dynamic/peak-demand surge pricing
 * on top of any {@link FareCalculationService} without modifying existing strategies.
 */
public class DynamicSurgeFareDecorator implements FareCalculationService {

    private final FareCalculationService delegate;
    private final BigDecimal surgeMultiplier;

    public DynamicSurgeFareDecorator(FareCalculationService delegate, BigDecimal surgeMultiplier) {
        this.delegate = Contract.requireNonNull(delegate, "delegate");
        this.surgeMultiplier = Contract.requireNonNull(surgeMultiplier, "surgeMultiplier");
        Contract.require(surgeMultiplier.compareTo(BigDecimal.ONE) >= 0,
                "surgeMultiplier must be >= 1.0");
    }

    @Override
    public Result<FareBreakdown, BusinessFailure> calculateFare(FareRequest request) {
        return delegate.calculateFare(request).map(this::applySurge);
    }

    @Override
    public Result<FareBreakdown, BusinessFailure> calculateFare(Train train,
                                                                TravelClass travelClass,
                                                                Passenger passenger,
                                                                int seatCount,
                                                                String couponCode,
                                                                boolean festivalActive) {
        return delegate.calculateFare(train, travelClass, passenger, seatCount, couponCode, festivalActive)
                .map(this::applySurge);
    }

    private FareBreakdown applySurge(FareBreakdown original) {
        if (surgeMultiplier.compareTo(BigDecimal.ONE) == 0) {
            return original;
        }
        Money surgedBase = MoneyMath.multiply(original.baseFare(), surgeMultiplier);
        Money surgeDelta = surgedBase.minus(original.baseFare());
        Money updatedFinal = original.finalFare().plus(surgeDelta);
        return new FareBreakdown(
                original.fareClass(),
                original.seatCount(),
                original.distanceKm(),
                surgedBase,
                original.classMultiplier(),
                original.reservationCharge(),
                original.superfastCharge(),
                original.applicableTax(),
                original.discount(),
                original.appliedDiscounts(),
                updatedFinal
        );
    }
}
