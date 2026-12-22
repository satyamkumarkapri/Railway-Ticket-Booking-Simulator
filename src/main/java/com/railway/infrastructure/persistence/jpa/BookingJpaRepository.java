package com.railway.infrastructure.persistence.jpa;

import com.railway.domain.enums.BookingStatus;
import com.railway.infrastructure.persistence.entity.BookingEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface BookingJpaRepository extends JpaRepository<BookingEntity, String> {

    Optional<BookingEntity> findByPnr(String pnr);

    boolean existsByPnr(String pnr);

    List<BookingEntity> findByPassengerIdOrderByBookingDateDesc(String passengerId);

    List<BookingEntity> findByTrainIdOrderByBookingDateDesc(String trainId);

    List<BookingEntity> findByStatusOrderByBookingDateDesc(BookingStatus status);

    @Query("""
            SELECT b FROM BookingEntity b
            WHERE b.trainId = :trainId
              AND b.journeyDate = :journeyDate
              AND b.status IN ('PENDING', 'CONFIRMED')
            ORDER BY b.bookingDate ASC
            """)
    List<BookingEntity> findActiveBookings(@Param("trainId") String trainId,
                                           @Param("journeyDate") LocalDate journeyDate);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM BookingEntity b WHERE b.pnr = :pnr")
    Optional<BookingEntity> findByPnrForUpdate(@Param("pnr") String pnr);
}
