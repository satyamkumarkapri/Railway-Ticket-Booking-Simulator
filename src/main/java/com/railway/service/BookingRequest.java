package com.railway.service;

import com.railway.domain.enums.TravelClass;
import com.railway.domain.model.Passenger;
import com.railway.domain.valueobject.SeatPreference;
import com.railway.validation.Contract;

import java.time.LocalDate;

/**
 * Immutable command object describing a ticket booking request.
 */
public record BookingRequest(
        String trainNumber,
        TravelClass travelClass,
        int seatCount,
        SeatPreference seatPreference,
        Passenger passenger,
        LocalDate journeyDate
) {
    public BookingRequest {
        trainNumber = Contract.requireNonBlank(trainNumber, "trainNumber");
        Contract.requireNonNull(travelClass, "travelClass");
        Contract.require(seatCount > 0, "seatCount must be at least 1");
        Contract.require(seatCount <= 6, "Maximum 6 seats can be booked in a single ticket");
        seatPreference = seatPreference == null ? SeatPreference.any() : seatPreference;
        Contract.requireNonNull(passenger, "passenger");
        journeyDate = journeyDate == null ? LocalDate.now() : journeyDate;
    }
}
