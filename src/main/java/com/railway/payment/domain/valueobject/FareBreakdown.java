package com.railway.payment.domain.valueobject;

import com.railway.domain.valueobject.Money;
import com.railway.validation.Contract;

import java.math.BigDecimal;
import java.util.List;

/**
 * Immutable value object representing the full itemized breakdown of a railway ticket fare.
 * All monetary amounts strictly reuse Part 1's immutable {@link Money} ({@code long} paise).
 */
public record FareBreakdown(
        FareClassCode fareClass,
        int seatCount,
        int distanceKm,
        Money baseFare,
        BigDecimal classMultiplier,
        Money reservationCharge,
        Money superfastCharge,
        Money applicableTax,
        Money discount,
        List<DiscountLine> appliedDiscounts,
        Money finalFare
) {
    public FareBreakdown {
        Contract.requireNonNull(fareClass, "fareClass");
        Contract.require(seatCount > 0, "seatCount must be positive");
        Contract.require(distanceKm >= 0, "distanceKm cannot be negative");
        Contract.requireNonNull(baseFare, "baseFare").requireNonNegative("Base fare");
        Contract.requireNonNull(classMultiplier, "classMultiplier");
        Contract.require(classMultiplier.compareTo(BigDecimal.ZERO) > 0, "classMultiplier must be positive");
        Contract.requireNonNull(reservationCharge, "reservationCharge").requireNonNegative("Reservation charge");
        Contract.requireNonNull(superfastCharge, "superfastCharge").requireNonNegative("Superfast charge");
        Contract.requireNonNull(applicableTax, "applicableTax").requireNonNegative("Applicable tax");
        Contract.requireNonNull(discount, "discount").requireNonNegative("Discount");
        appliedDiscounts = appliedDiscounts == null ? List.of() : List.copyOf(appliedDiscounts);
        Contract.requireNonNull(finalFare, "finalFare").requireNonNegative("Final fare");
    }

    public Money subtotalBeforeDiscount() {
        return baseFare.plus(reservationCharge).plus(superfastCharge).plus(applicableTax);
    }

    public String formatSummary() {
        StringBuilder sb = new StringBuilder();
        sb.append("----------------------------------------\n");
        sb.append(String.format("  Class             : %s (x%s)%n", fareClass, classMultiplier.stripTrailingZeros().toPlainString()));
        sb.append(String.format("  Distance / Seats  : %d km | %d seat(s)%n", distanceKm, seatCount));
        sb.append(String.format("  Base Fare         : %s%n", baseFare.format()));
        sb.append(String.format("  Reservation Chg   : %s%n", reservationCharge.format()));
        if (superfastCharge.isPositive()) {
            sb.append(String.format("  Superfast Chg     : %s%n", superfastCharge.format()));
        }
        sb.append(String.format("  Applicable Tax    : %s%n", applicableTax.format()));
        sb.append(String.format("  Discount          : -%s%n", discount.format()));
        for (DiscountLine line : appliedDiscounts) {
            sb.append(String.format("    * %-14s : -%s (%s)%n", line.code(), line.amount().format(), line.description()));
        }
        sb.append("----------------------------------------\n");
        sb.append(String.format("  FINAL FARE        : %s%n", finalFare.format()));
        sb.append("----------------------------------------");
        return sb.toString();
    }
}
