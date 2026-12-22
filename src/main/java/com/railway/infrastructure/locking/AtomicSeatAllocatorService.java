package com.railway.infrastructure.locking;

import com.railway.domain.enums.SeatStatus;
import com.railway.infrastructure.persistence.jpa.SeatJpaRepository;
import com.railway.validation.Contract;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Atomic single-statement compare-and-swap seat allocation.
 * Eliminates check-then-act races by combining the availability predicate ({@code status = 'AVAILABLE'})
 * and state update ({@code status = 'BOOKED'}) in one atomic SQL UPDATE.
 */
@Service
public class AtomicSeatAllocatorService {

    private final SeatJpaRepository seatJpa;

    public AtomicSeatAllocatorService(SeatJpaRepository seatJpa) {
        this.seatJpa = seatJpa;
    }

    @Transactional
    public boolean tryClaimSeatAtomically(String seatPk) {
        Contract.requireNonBlank(seatPk, "seatPk");
        int updatedRows = seatJpa.atomicTransitionStatus(seatPk, SeatStatus.AVAILABLE, SeatStatus.BOOKED);
        return updatedRows == 1;
    }

    @Transactional
    public boolean tryReserveSeatAtomically(String seatPk) {
        Contract.requireNonBlank(seatPk, "seatPk");
        int updatedRows = seatJpa.atomicTransitionStatus(seatPk, SeatStatus.AVAILABLE, SeatStatus.RESERVED);
        return updatedRows == 1;
    }

    @Transactional
    public boolean releaseBookedSeatAtomically(String seatPk) {
        Contract.requireNonBlank(seatPk, "seatPk");
        int updatedRows = seatJpa.atomicTransitionStatus(seatPk, SeatStatus.BOOKED, SeatStatus.AVAILABLE);
        if (updatedRows == 0) {
            updatedRows = seatJpa.atomicTransitionStatus(seatPk, SeatStatus.RESERVED, SeatStatus.AVAILABLE);
        }
        return updatedRows == 1;
    }
}
