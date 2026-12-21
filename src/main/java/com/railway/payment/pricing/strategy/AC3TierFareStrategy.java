package com.railway.payment.pricing.strategy;

import com.railway.domain.valueobject.Money;
import com.railway.payment.domain.valueobject.FareClassCode;

import java.math.BigDecimal;

/**
 * AC 3-Tier (3A) fare strategy: 2.0x multiplier, ₹40 reservation fee, 5% GST.
 */
public final class AC3TierFareStrategy implements FareStrategy {

    private static final BigDecimal MULTIPLIER = new BigDecimal("2.00");
    private static final Money RESERVATION = Money.ofRupees(40);
    private static final BigDecimal TAX_PERCENT = new BigDecimal("5");

    @Override
    public FareClassCode classCode() {
        return FareClassCode.THIRD_AC;
    }

    @Override
    public long ratePerKmPaise() {
        return 150L; // ₹1.50 / km
    }

    @Override
    public BigDecimal classMultiplier() {
        return MULTIPLIER;
    }

    @Override
    public Money reservationCharge() {
        return RESERVATION;
    }

    @Override
    public BigDecimal taxPercentage() {
        return TAX_PERCENT;
    }
}
