package com.railway.payment.pricing.service;

import com.railway.domain.valueobject.Money;
import com.railway.payment.domain.valueobject.MoneyMath;
import com.railway.payment.failure.BusinessFailure;
import com.railway.payment.failure.Result;
import com.railway.validation.Contract;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Discount engine orchestrating the Chain of Responsibility pipeline with explicit
 * stacking rules, single-use coupon tracking, and a hard maximum discount cap.
 */
public class DiscountService {

    private static final Logger log = LoggerFactory.getLogger(DiscountService.class);
    private static final BigDecimal DEFAULT_MAX_DISCOUNT_PERCENT = new BigDecimal("60");

    private final Map<String, Coupon> coupons = new ConcurrentHashMap<>();
    private final Set<String> redeemedSingleUseCoupons = ConcurrentHashMap.newKeySet();
    private final List<DiscountRule> chain;
    private final BigDecimal maxDiscountPercent;

    public DiscountService() {
        this(DEFAULT_MAX_DISCOUNT_PERCENT);
    }

    public DiscountService(BigDecimal maxDiscountPercent) {
        Contract.requireNonNull(maxDiscountPercent, "maxDiscountPercent");
        Contract.require(maxDiscountPercent.compareTo(BigDecimal.ZERO) > 0
                && maxDiscountPercent.compareTo(new BigDecimal("100")) <= 0,
                "maxDiscountPercent must be in (0, 100]");
        this.maxDiscountPercent = maxDiscountPercent;
        registerDefaultCoupons();
        this.chain = List.of(
                DiscountRules.seniorCitizenRule(),
                DiscountRules.studentRule(),
                DiscountRules.groupBookingRule(),
                DiscountRules.festivalRule(),
                DiscountRules.couponRule(coupons, redeemedSingleUseCoupons)
        );
    }

    private void registerDefaultCoupons() {
        registerCoupon(Coupon.percentage(
                "RAIL10", new BigDecimal("10"), Money.ofRupees(200), Money.ofRupees(500),
                false, "10% off up to ₹500"));
        registerCoupon(Coupon.fixed(
                "WELCOME100", Money.ofRupees(100), Money.ofRupees(300),
                true, "₹100 flat off (single-use)"));
        registerCoupon(Coupon.fixed(
                "SUPER250", Money.ofRupees(250), Money.ofRupees(1000),
                true, "₹250 flat off on orders >= ₹1000 (single-use)"));
        registerCoupon(Coupon.percentage(
                "DIWALI20", new BigDecimal("20"), Money.ofRupees(500), Money.ofRupees(750),
                false, "20% Festive Special up to ₹750"));
    }

    public final void registerCoupon(Coupon coupon) {
        Contract.requireNonNull(coupon, "coupon");
        coupons.put(coupon.code(), coupon);
    }

    /**
     * Evaluates all applicable discount rules without committing single-use coupon consumption.
     */
    public Result<DiscountContext, BusinessFailure> evaluateDiscounts(FareRequest request, Money grossFare) {
        Contract.requireNonNull(request, "request");
        Contract.requireNonNull(grossFare, "grossFare").requireNonNegative("grossFare");

        Money maxCap = MoneyMath.percentage(grossFare, maxDiscountPercent);
        DiscountContext context = new DiscountContext(request, grossFare, maxCap);

        for (DiscountRule rule : chain) {
            Result<Void, BusinessFailure> step = rule.apply(context);
            if (step instanceof Result.Failure<Void, BusinessFailure> failure) {
                log.debug("Discount rejected: {} - {}", failure.error().code(), failure.error().message());
                return Result.failure(failure.error());
            }
        }
        return Result.success(context);
    }

    /**
     * Marks a single-use coupon as consumed after a booking/payment is confirmed.
     */
    public void markCouponRedeemed(String couponCode) {
        if (couponCode == null || couponCode.isBlank()) {
            return;
        }
        String normalized = couponCode.trim().toUpperCase();
        Coupon coupon = coupons.get(normalized);
        if (coupon != null && coupon.singleUse()) {
            redeemedSingleUseCoupons.add(normalized);
            log.info("Single-use coupon redeemed: {}", normalized);
        }
    }

    public boolean isCouponAvailable(String couponCode) {
        if (couponCode == null || couponCode.isBlank()) {
            return false;
        }
        String normalized = couponCode.trim().toUpperCase();
        Coupon coupon = coupons.get(normalized);
        if (coupon == null) {
            return false;
        }
        return !coupon.singleUse() || !redeemedSingleUseCoupons.contains(normalized);
    }

    public List<Coupon> listCoupons() {
        return List.copyOf(coupons.values());
    }
}
