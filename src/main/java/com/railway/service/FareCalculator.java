package com.railway.service;

import com.railway.domain.enums.TravelClass;
import com.railway.domain.model.Train;
import com.railway.domain.valueobject.Money;

/**
 * Extension point for fare calculation.
 * Part 2 (Fare Pricing, Discounts, Dynamic Pricing, Taxes) can implement this interface
 * and inject it into {@link BookingService} without altering any domain classes.
 */
public interface FareCalculator {

    /**
     * Calculates the total fare for {@code seatCount} seats of {@code travelClass} on {@code train}.
     * Precondition: {@code train != null && travelClass != null && seatCount > 0}.
     * Postcondition: returned {@link Money} is non-negative.
     */
    Money calculateFare(Train train, TravelClass travelClass, int seatCount);
}
