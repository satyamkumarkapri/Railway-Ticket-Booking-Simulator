package com.railway.payment.pricing.service;

import com.railway.domain.valueobject.Money;
import com.railway.payment.domain.enums.DiscountType;
import com.railway.payment.domain.enums.PassengerCategory;
import com.railway.payment.domain.valueobject.DiscountLine;
import com.railway.payment.domain.valueobject.MoneyMath;
import com.railway.payment.failure.BusinessFailure;
import com.railway.payment.failure.Result;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;

/**
 * Standard railway discount rule implementations used inside the {@link DiscountService}
 * Chain of Responsibility pipeline.
 */
public final class DiscountRules {

    private static final BigDecimal STUDENT_PERCENT = new BigDecimal("25");
    private static final BigDecimal SENIOR_PERCENT = new BigDecimal("40");
    private static final BigDecimal FESTIVAL_PERCENT = new BigDecimal("10");
    private static final BigDecimal GROUP_PERCENT = new BigDecimal("15");

    private DiscountRules() {
    }

    /**
     * Student concession: 25% off base/gross fare when passenger category is {@code STUDENT}
     * and age is between 5 and 35. Mutually exclusive with Senior Citizen concession.
     */
    public static DiscountRule studentRule() {
        return context -> {
            FareRequest req = context.getRequest();
            if (req.passengerCategory() == PassengerCategory.STUDENT
                    && !context.isConcessionApplied()
                    && req.passengerAge() >= 5 && req.passengerAge() <= 35) {
                Money amt = MoneyMath.percentage(context.getGrossFare(), STUDENT_PERCENT);
                context.addDiscount(new DiscountLine(
                        "STUDENT", "25% Student Concession", DiscountType.PERCENTAGE, amt), true);
            }
            return Result.success(null);
        };
    }

    /**
     * Senior Citizen concession: 40% off when passenger category is {@code SENIOR_CITIZEN}
     * (or age >= 60). Mutually exclusive with Student concession.
     */
    public static DiscountRule seniorCitizenRule() {
        return context -> {
            FareRequest req = context.getRequest();
            if (!context.isConcessionApplied()
                    && (req.passengerCategory() == PassengerCategory.SENIOR_CITIZEN || req.passengerAge() >= 60)) {
                Money amt = MoneyMath.percentage(context.getGrossFare(), SENIOR_PERCENT);
                context.addDiscount(new DiscountLine(
                        "SENIOR", "40% Senior Citizen Concession", DiscountType.PERCENTAGE, amt), true);
            }
            return Result.success(null);
        };
    }

    /**
     * Group booking discount: 15% off when 4 or more seats are booked together.
     */
    public static DiscountRule groupBookingRule() {
        return context -> {
            if (context.getRequest().seatCount() >= 4) {
                Money amt = MoneyMath.percentage(context.getGrossFare(), GROUP_PERCENT);
                context.addDiscount(new DiscountLine(
                        "GROUP4", "15% Group Booking Discount (4+ seats)", DiscountType.PERCENTAGE, amt), false);
            }
            return Result.success(null);
        };
    }

    /**
     * Seasonal festival discount: 10% off when festival pricing is active.
     */
    public static DiscountRule festivalRule() {
        return context -> {
            if (context.getRequest().festivalActive()) {
                Money amt = MoneyMath.percentage(context.getGrossFare(), FESTIVAL_PERCENT);
                context.addDiscount(new DiscountLine(
                        "FESTIVAL", "10% Festival Offer", DiscountType.PERCENTAGE, amt), false);
            }
            return Result.success(null);
        };
    }

    /**
     * Promotional coupon rule validating existence, single-use reuse, and minimum fare eligibility.
     */
    public static DiscountRule couponRule(Map<String, Coupon> coupons, Set<String> redeemedSingleUseCoupons) {
        return context -> {
            String code = context.getRequest().couponCode();
            if (code == null || code.isBlank()) {
                return Result.success(null);
            }
            String normalized = code.trim().toUpperCase();
            Coupon coupon = coupons.get(normalized);
            if (coupon == null) {
                return Result.failure(new BusinessFailure.InvalidCoupon("Unknown coupon code: " + normalized));
            }
            if (coupon.singleUse() && redeemedSingleUseCoupons.contains(normalized)) {
                return Result.failure(new BusinessFailure.InvalidCoupon(
                        "Single-use coupon has already been redeemed: " + normalized));
            }
            if (context.getGrossFare().compareTo(coupon.minimumFare()) < 0) {
                return Result.failure(new BusinessFailure.InvalidCoupon(
                        "Coupon " + normalized + " requires minimum fare of " + coupon.minimumFare().format()));
            }
            Money rawDiscount = coupon.type() == DiscountType.PERCENTAGE
                    ? MoneyMath.percentage(context.getGrossFare(), coupon.percentageValue())
                    : coupon.fixedAmount();
            if (coupon.maximumDiscount() != null) {
                rawDiscount = MoneyMath.min(rawDiscount, coupon.maximumDiscount());
            }
            context.addDiscount(new DiscountLine(
                    coupon.code(), coupon.description(), coupon.type(), rawDiscount), false);
            return Result.success(null);
        };
    }
}
