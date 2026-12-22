package com.railway.infrastructure.persistence.jpa;

import com.railway.infrastructure.persistence.entity.TicketEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TicketJpaRepository extends JpaRepository<TicketEntity, String> {

    Optional<TicketEntity> findByBookingId(String bookingId);

    Optional<TicketEntity> findByPnr(String pnr);
}
