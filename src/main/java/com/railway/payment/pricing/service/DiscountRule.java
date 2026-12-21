package com.railway.payment.pricing.service;

import com.railway.payment.failure.BusinessFailure;
import com.railway.payment.failure.Result;

/**
 * Chain of Responsibility handler interface for evaluating and applying discount rules.
 */
@FunctionalInterface
public interface DiscountRule {

    /**
     * Applies this discount rule to {@code context} if eligible.
     * Returns {@link Result.Failure} with {@link BusinessFailure.InvalidCoupon} only
     * when a user explicitly supplied an invalid or already-used coupon.
     */
    Result<Void, BusinessFailure> apply(DiscountContext context);
}
