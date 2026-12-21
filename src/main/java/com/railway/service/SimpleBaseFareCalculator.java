package com.railway.service;

import com.railway.domain.enums.TravelClass;
import com.railway.domain.model.Train;
import com.railway.domain.valueobject.Money;
import com.railway.validation.Contract;

/**
 * Part 1 baseline {@link FareCalculator} multiplying the train's configured base fare
 * (in exact {@code long} paise) by the number of requested seats.
 */
public class SimpleBaseFareCalculator implements FareCalculator {

    @Override
    public Money calculateFare(Train train, TravelClass travelClass, int seatCount) {
        Contract.requireNonNull(train, "train");
        Contract.requireNonNull(travelClass, "travelClass");
        Contract.require(seatCount > 0, "seatCount must be positive");

        Money perSeatFare = train.getBaseFare(travelClass)
                .orElseThrow(() -> new IllegalArgumentException(
                        "No base fare configured for class " + travelClass + " on train " + train.getTrainNumber()));

        Money total = perSeatFare.times(seatCount).requireNonNegative("Total calculated fare");
        Contract.ensure(!total.isNegative(), "Calculated fare must never be negative");
        return total;
    }
}
