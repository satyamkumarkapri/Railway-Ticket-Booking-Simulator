package com.railway.payment.domain.enums;

import com.railway.domain.valueobject.Money;

import java.math.BigDecimal;

/**
 * Train service categories influencing base distance rate multiplier and superfast surcharge.
 */
public enum TrainCategory {
    PASSENGER("Passenger", new BigDecimal("0.85"), Money.ZERO_INR),
    EXPRESS("Express", new BigDecimal("1.00"), Money.ZERO_INR),
    SUPERFAST("Superfast", new BigDecimal("1.10"), Money.ofRupees(45)),
    SHATABDI("Shatabdi", new BigDecimal("1.30"), Money.ofRupees(75)),
    DURONTO("Duronto", new BigDecimal("1.25"), Money.ofRupees(60)),
    RAJDHANI("Rajdhani", new BigDecimal("1.40"), Money.ofRupees(75));

    private final String displayName;
    private final BigDecimal rateMultiplier;
    private final Money superfastSurcharge;

    TrainCategory(String displayName, BigDecimal rateMultiplier, Money superfastSurcharge) {
        this.displayName = displayName;
        this.rateMultiplier = rateMultiplier;
        this.superfastSurcharge = superfastSurcharge;
    }

    public String getDisplayName() {
        return displayName;
    }

    public BigDecimal getRateMultiplier() {
        return rateMultiplier;
    }

    public Money getSuperfastSurcharge() {
        return superfastSurcharge;
    }

    /**
     * Infers a reasonable {@link TrainCategory} from a Part 1 {@code Train} name when not explicitly provided.
     */
    public static TrainCategory inferFromTrainName(String trainName) {
        if (trainName == null || trainName.isBlank()) {
            return EXPRESS;
        }
        String normalized = trainName.toLowerCase();
        if (normalized.contains("rajdhani")) {
            return RAJDHANI;
        }
        if (normalized.contains("shatabdi")) {
            return SHATABDI;
        }
        if (normalized.contains("duronto")) {
            return DURONTO;
        }
        if (normalized.contains("superfast") || normalized.contains("sf")) {
            return SUPERFAST;
        }
        if (normalized.contains("passenger")) {
            return PASSENGER;
        }
        return EXPRESS;
    }
}
