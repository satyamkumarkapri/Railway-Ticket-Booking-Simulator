package com.railway.payment.refund;

import com.railway.domain.valueobject.Money;
import com.railway.payment.domain.valueobject.MoneyMath;
import com.railway.validation.Contract;

import java.math.BigDecimal;

/**
 * Configurable business policy computing cancellation charges for ticket refunds.
 * Rules mimic realistic Indian Railways slabs:
 * <ul>
 *     <li>&gt;= 48 hours before departure: 10% cancellation fee (min ₹60, capped at gross amount).</li>
 *     <li>12 to 47 hours before departure: 25% cancellation fee.</li>
 *     <li>4 to 11 hours before departure: 50% cancellation fee.</li>
 *     <li>&lt; 4 hours before departure: 100% (non-refundable).</li>
 *     <li>Failed payment reversal: ₹0 cancellation charge.</li>
 * </ul>
 */
@FunctionalInterface
public interface CancellationChargePolicy {

    Money calculateCharge(Money grossRefundAmount, int hoursBeforeDeparture, boolean reversal);

    static CancellationChargePolicy standardRailwayPolicy() {
        return (gross, hours, reversal) -> {
            Contract.requireNonNull(gross, "grossRefundAmount").requireNonNegative("Gross refund amount");
            if (reversal) {
                return Money.ZERO_INR;
            }
            if (hours >= 48) {
                Money pct = MoneyMath.percentage(gross, new BigDecimal("10"));
                Money floor = Money.ofRupees(60);
                return MoneyMath.min(gross, MoneyMath.max(pct, floor));
            }
            if (hours >= 12) {
                return MoneyMath.percentage(gross, new BigDecimal("25"));
            }
            if (hours >= 4) {
                return MoneyMath.percentage(gross, new BigDecimal("50"));
            }
            return gross;
        };
    }

    static CancellationChargePolicy zeroChargePolicy() {
        return (gross, hours, reversal) -> Money.ZERO_INR;
    }
}
