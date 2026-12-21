package com.railway.repository;

import com.railway.domain.enums.BookingStatus;
import com.railway.domain.identifier.BookingId;
import com.railway.domain.identifier.PassengerId;
import com.railway.domain.identifier.TrainId;
import com.railway.domain.model.Booking;
import com.railway.domain.valueobject.PNR;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Repository contract for {@link Booking} aggregates.
 * <p>
 * <b>Invariants:</b>
 * <ul>
 *     <li>Every stored booking has a unique {@link BookingId}.</li>
 *     <li>Every stored booking has a unique {@link PNR}.</li>
 * </ul>
 */
public interface BookingRepository extends Repository<Booking, BookingId> {

    /**
     * Saves a booking while enforcing unique PNR constraint.
     *
     * @throws com.railway.exception.DuplicateBookingException if a different booking already uses the same PNR
     */
    @Override
    Booking save(Booking booking);

    /**
     * Finds a booking by its unique {@link PNR}.
     */
    Optional<Booking> findByPnr(PNR pnr);

    /**
     * Checks whether a booking already exists with the given {@link PNR}.
     */
    boolean existsByPnr(PNR pnr);

    /**
     * Returns all bookings created by the given passenger.
     */
    List<Booking> findByPassengerId(PassengerId passengerId);

    /**
     * Returns all bookings for the specified train.
     */
    List<Booking> findByTrainId(TrainId trainId);

    /**
     * Returns all bookings with the specified status.
     */
    List<Booking> findByStatus(BookingStatus status);

    /**
     * Returns all active ({@code PENDING} or {@code CONFIRMED}) bookings for a train and journey date.
     */
    List<Booking> findActiveBookings(TrainId trainId, LocalDate journeyDate);
}
