package com.railway.infrastructure.persistence.dto;

import com.railway.domain.enums.BookingStatus;
import com.railway.domain.enums.TravelClass;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Read-only summary DTO for booking reporting and console queries.
 */
public record BookingSummaryDto(
        String bookingId,
        String pnr,
        String passengerId,
        String passengerName,
        String trainNumber,
        String trainName,
        TravelClass travelClass,
        LocalDate journeyDate,
        LocalDateTime bookingDate,
        long totalFarePaise,
        String currency,
        BookingStatus status
) {
}
