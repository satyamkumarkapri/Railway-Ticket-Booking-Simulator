package com.railway.payment.pricing.service;

import com.railway.domain.valueobject.Money;
import com.railway.payment.domain.enums.PassengerCategory;
import com.railway.payment.domain.enums.TrainCategory;
import com.railway.payment.domain.valueobject.FareClassCode;
import com.railway.validation.Contract;

/**
 * Immutable input describing a fare calculation request.
 */
public record FareRequest(
        TrainCategory trainCategory,
        int distanceKm,
        FareClassCode fareClass,
        PassengerCategory passengerCategory,
        int passengerAge,
        int seatCount,
        String couponCode,
        boolean festivalActive,
        Money baseFareOverride
) {
    public FareRequest {
        Contract.requireNonNull(trainCategory, "trainCategory");
        Contract.require(distanceKm > 0, "distanceKm must be positive");
        Contract.requireNonNull(fareClass, "fareClass");
        Contract.requireNonNull(passengerCategory, "passengerCategory");
        Contract.require(passengerAge >= 1 && passengerAge <= 120, "passengerAge must be in [1, 120]");
        Contract.require(seatCount > 0, "seatCount must be positive");
        couponCode = (couponCode == null || couponCode.isBlank()) ? null : couponCode.trim().toUpperCase();
        if (baseFareOverride != null) {
            baseFareOverride.requireNonNegative("baseFareOverride");
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private TrainCategory trainCategory = TrainCategory.EXPRESS;
        private int distanceKm = 500;
        private FareClassCode fareClass = FareClassCode.SLEEPER;
        private PassengerCategory passengerCategory = PassengerCategory.ADULT;
        private int passengerAge = 28;
        private int seatCount = 1;
        private String couponCode;
        private boolean festivalActive;
        private Money baseFareOverride;

        public Builder trainCategory(TrainCategory trainCategory) {
            this.trainCategory = trainCategory;
            return this;
        }

        public Builder distanceKm(int distanceKm) {
            this.distanceKm = distanceKm;
            return this;
        }

        public Builder fareClass(FareClassCode fareClass) {
            this.fareClass = fareClass;
            return this;
        }

        public Builder passengerCategory(PassengerCategory passengerCategory) {
            this.passengerCategory = passengerCategory;
            return this;
        }

        public Builder passengerAge(int passengerAge) {
            this.passengerAge = passengerAge;
            return this;
        }

        public Builder seatCount(int seatCount) {
            this.seatCount = seatCount;
            return this;
        }

        public Builder couponCode(String couponCode) {
            this.couponCode = couponCode;
            return this;
        }

        public Builder festivalActive(boolean festivalActive) {
            this.festivalActive = festivalActive;
            return this;
        }

        public Builder baseFareOverride(Money baseFareOverride) {
            this.baseFareOverride = baseFareOverride;
            return this;
        }

        public FareRequest build() {
            return new FareRequest(
                    trainCategory, distanceKm, fareClass, passengerCategory,
                    passengerAge, seatCount, couponCode, festivalActive, baseFareOverride
            );
        }
    }
}
