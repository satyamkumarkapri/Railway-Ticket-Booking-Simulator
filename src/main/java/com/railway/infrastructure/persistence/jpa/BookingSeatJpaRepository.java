package com.railway.infrastructure.persistence.jpa;

import com.railway.infrastructure.persistence.entity.BookingSeatEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface BookingSeatJpaRepository extends JpaRepository<BookingSeatEntity, Long> {

    List<BookingSeatEntity> findByBookingId(String bookingId);

    List<BookingSeatEntity> findByBookingIdAndActiveTrue(String bookingId);

    List<BookingSeatEntity> findByTrainIdAndJourneyDateAndActiveTrue(String trainId, LocalDate journeyDate);

    Optional<BookingSeatEntity> findByBookingIdAndSeatPk(String bookingId, String seatPk);

    boolean existsByActiveAllocationKey(String activeAllocationKey);
}
