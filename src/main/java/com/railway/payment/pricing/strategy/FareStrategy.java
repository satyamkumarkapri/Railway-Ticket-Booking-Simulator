package com.railway.payment.pricing.strategy;

import com.railway.domain.valueobject.Money;
import com.railway.payment.domain.enums.TrainCategory;
import com.railway.payment.domain.valueobject.FareClassCode;
import com.railway.payment.domain.valueobject.MoneyMath;
import com.railway.validation.Contract;

import java.math.BigDecimal;

/**
 * Strategy Pattern interface encapsulating travel-class-specific pricing rules.
 * Adding a new travel class requires only a new implementation registered in
 * {@link FareStrategyRegistry} — zero changes to booking or core fare logic (OCP).
 */
public interface FareStrategy {

    FareClassCode classCode();

    default boolean supports(FareClassCode code) {
        return code != null && classCode().code().equals(code.code());
    }

    /**
     * Base rate per kilometre in paise (exact integer arithmetic).
     */
    long ratePerKmPaise();

    /**
     * Multiplier distinguishing this travel class relative to baseline sleeper (1.00).
     */
    BigDecimal classMultiplier();

    /**
     * Fixed reservation charge per seat.
     */
    Money reservationCharge();

    /**
     * Applicable tax percentage (e.g., {@code 0} for non-AC, {@code 5} for 5% GST on AC classes).
     */
    BigDecimal taxPercentage();

    /**
     * Calculates total base fare (distance * ratePerKm * trainCategoryMultiplier * seatCount).
     */
    default Money calculateBaseFare(TrainCategory category, int distanceKm, int seatCount) {
        Contract.requireNonNull(category, "trainCategory");
        Contract.require(distanceKm > 0, "distanceKm must be positive");
        Contract.require(seatCount > 0, "seatCount must be positive");
        long rawPaise = Math.multiplyExact(ratePerKmPaise(), distanceKm);
        Money perSeat = MoneyMath.multiply(Money.nonNegativePaise(rawPaise), category.getRateMultiplier());
        return perSeat.times(seatCount);
    }
}
