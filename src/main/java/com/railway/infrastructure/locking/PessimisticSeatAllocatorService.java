package com.railway.infrastructure.locking;

import com.railway.domain.enums.SeatStatus;
import com.railway.domain.enums.TravelClass;
import com.railway.domain.identifier.TrainId;
import com.railway.infrastructure.persistence.entity.SeatEntity;
import com.railway.infrastructure.persistence.jpa.SeatJpaRepository;
import com.railway.validation.Contract;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * Demonstrates Pessimistic Locking ({@code SELECT ... FOR UPDATE}) for seat allocation.
 * Row-level locks held within the database transaction prevent concurrent readers from
 * claiming the same available seats simultaneously.
 */
@Service
public class PessimisticSeatAllocatorService {

    private static final Logger log = LoggerFactory.getLogger(PessimisticSeatAllocatorService.class);

    private final SeatJpaRepository seatJpa;

    public PessimisticSeatAllocatorService(SeatJpaRepository seatJpa) {
        this.seatJpa = seatJpa;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public List<SeatEntity> allocateWithPessimisticLock(TrainId trainId, TravelClass travelClass, int seatCount) {
        Contract.requireNonNull(trainId, "trainId");
        Contract.requireNonNull(travelClass, "travelClass");
        Contract.require(seatCount > 0, "seatCount must be positive");

        List<SeatEntity> lockedAvailable = seatJpa.findAvailableSeatsForUpdate(trainId.value(), travelClass);
        if (lockedAvailable.size() < seatCount) {
            throw new IllegalStateException("Insufficient available seats under pessimistic lock: requested="
                    + seatCount + ", available=" + lockedAvailable.size());
        }

        List<SeatEntity> allocated = new ArrayList<>(seatCount);
        for (int i = 0; i < seatCount; i++) {
            SeatEntity seat = lockedAvailable.get(i);
            seat.setStatus(SeatStatus.BOOKED);
            allocated.add(seatJpa.save(seat));
        }
        log.debug("Pessimistic lock allocated {} seat(s) on train={} class={}",
                allocated.size(), trainId, travelClass);
        return allocated;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public SeatEntity lockAndBookSpecificSeat(String seatPk) {
        Contract.requireNonBlank(seatPk, "seatPk");
        SeatEntity seat = seatJpa.findByIdForUpdate(seatPk)
                .orElseThrow(() -> new IllegalArgumentException("Seat not found: " + seatPk));
        if (seat.getStatus() != SeatStatus.AVAILABLE) {
            throw new IllegalStateException("Seat " + seatPk + " is already " + seat.getStatus());
        }
        seat.setStatus(SeatStatus.BOOKED);
        return seatJpa.saveAndFlush(seat);
    }
}
