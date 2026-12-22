package com.railway.infrastructure.persistence.dto;

import com.railway.domain.enums.SeatStatus;
import com.railway.domain.enums.SeatType;
import com.railway.domain.enums.TravelClass;

/**
 * Read-only application DTO representing seat inventory without exposing JPA entities.
 */
public record SeatInventoryDto(
        String trainId,
        String seatCode,
        String coachNumber,
        int seatNumber,
        TravelClass travelClass,
        SeatType seatType,
        SeatStatus status,
        long version
) {
}
