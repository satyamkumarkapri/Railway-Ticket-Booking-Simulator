package com.railway.infrastructure.persistence.repository;

import com.railway.domain.enums.TravelClass;
import com.railway.domain.identifier.TrainId;
import com.railway.infrastructure.persistence.dto.SeatInventoryDto;

import java.util.List;

/**
 * Port for querying seat inventory across trains and classes without leaking JPA entities.
 */
public interface SeatInventoryRepository {

    List<SeatInventoryDto> findSeatInventory(TrainId trainId);

    List<SeatInventoryDto> findAvailableSeats(TrainId trainId, TravelClass travelClass);
}
