package com.railway.infrastructure.persistence.jpa;

import com.railway.domain.enums.SeatStatus;
import com.railway.domain.enums.TravelClass;
import com.railway.infrastructure.persistence.entity.SeatEntity;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SeatJpaRepository extends JpaRepository<SeatEntity, String> {

    List<SeatEntity> findByTrainIdOrderByCoachNumberAscSeatNumberAsc(String trainId);

    List<SeatEntity> findByTrainIdAndTravelClassAndStatusOrderByCoachNumberAscSeatNumberAsc(
            String trainId, TravelClass travelClass, SeatStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "3000"))
    @Query("SELECT s FROM SeatEntity s WHERE s.seatPk = :seatPk")
    Optional<SeatEntity> findByIdForUpdate(@Param("seatPk") String seatPk);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "3000"))
    @Query("""
            SELECT s FROM SeatEntity s
            WHERE s.trainId = :trainId
              AND s.travelClass = :travelClass
              AND s.status = 'AVAILABLE'
            ORDER BY s.coachNumber ASC, s.seatNumber ASC
            """)
    List<SeatEntity> findAvailableSeatsForUpdate(@Param("trainId") String trainId,
                                                 @Param("travelClass") TravelClass travelClass);

    /**
     * Single-statement atomic compare-and-swap seat allocation preventing check-then-act races.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE SeatEntity s
            SET s.status = :newStatus, s.version = s.version + 1
            WHERE s.seatPk = :seatPk AND s.status = :expectedStatus
            """)
    int atomicTransitionStatus(@Param("seatPk") String seatPk,
                               @Param("expectedStatus") SeatStatus expectedStatus,
                               @Param("newStatus") SeatStatus newStatus);
}
