package com.railway.infrastructure.persistence.repository;

import com.railway.domain.enums.SeatStatus;
import com.railway.domain.enums.TravelClass;
import com.railway.domain.identifier.TrainId;
import com.railway.infrastructure.persistence.dto.SeatInventoryDto;
import com.railway.infrastructure.persistence.entity.SeatEntity;
import com.railway.infrastructure.persistence.jpa.SeatJpaRepository;
import com.railway.validation.Contract;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
public class JpaSeatInventoryAdapter implements SeatInventoryRepository {

    private final SeatJpaRepository seatJpa;

    public JpaSeatInventoryAdapter(SeatJpaRepository seatJpa) {
        this.seatJpa = seatJpa;
    }

    @Override
    @Transactional(readOnly = true)
    public List<SeatInventoryDto> findSeatInventory(TrainId trainId) {
        Contract.requireNonNull(trainId, "trainId");
        return seatJpa.findByTrainIdOrderByCoachNumberAscSeatNumberAsc(trainId.value())
                .stream().map(this::toDto).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<SeatInventoryDto> findAvailableSeats(TrainId trainId, TravelClass travelClass) {
        Contract.requireNonNull(trainId, "trainId");
        Contract.requireNonNull(travelClass, "travelClass");
        return seatJpa.findByTrainIdAndTravelClassAndStatusOrderByCoachNumberAscSeatNumberAsc(
                        trainId.value(), travelClass, SeatStatus.AVAILABLE)
                .stream().map(this::toDto).toList();
    }

    private SeatInventoryDto toDto(SeatEntity s) {
        return new SeatInventoryDto(
                s.getTrainId(),
                s.getSeatCode(),
                s.getCoachNumber(),
                s.getSeatNumber(),
                s.getTravelClass(),
                s.getSeatType(),
                s.getStatus(),
                s.getVersion()
        );
    }
}
