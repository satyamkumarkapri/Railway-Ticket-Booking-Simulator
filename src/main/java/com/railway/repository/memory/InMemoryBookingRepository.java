package com.railway.repository.memory;

import com.railway.domain.enums.BookingStatus;
import com.railway.domain.identifier.BookingId;
import com.railway.domain.identifier.PassengerId;
import com.railway.domain.identifier.TrainId;
import com.railway.domain.model.Booking;
import com.railway.domain.valueobject.PNR;
import com.railway.exception.DuplicateBookingException;
import com.railway.repository.BookingRepository;
import com.railway.validation.Contract;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * In-memory implementation of {@link BookingRepository} for Part 1.
 */
public class InMemoryBookingRepository implements BookingRepository {

    private final Map<BookingId, Booking> byId = new LinkedHashMap<>();
    private final Map<PNR, BookingId> idByPnr = new LinkedHashMap<>();

    @Override
    public Booking save(Booking booking) {
        Contract.requireNonNull(booking, "booking");
        BookingId existingIdForPnr = idByPnr.get(booking.getPnr());
        if (existingIdForPnr != null && !existingIdForPnr.equals(booking.getBookingId())) {
            throw new DuplicateBookingException("Duplicate PNR detected: " + booking.getPnr());
        }

        Booking previous = byId.put(booking.getBookingId(), booking);
        if (previous != null && !previous.getPnr().equals(booking.getPnr())) {
            idByPnr.remove(previous.getPnr());
        }
        idByPnr.put(booking.getPnr(), booking.getBookingId());
        Contract.ensure(findByPnr(booking.getPnr()).isPresent(), "Saved booking must be retrievable by PNR");
        return booking;
    }

    @Override
    public Optional<Booking> findById(BookingId id) {
        Contract.requireNonNull(id, "bookingId");
        return Optional.ofNullable(byId.get(id));
    }

    @Override
    public Optional<Booking> findByPnr(PNR pnr) {
        Contract.requireNonNull(pnr, "pnr");
        BookingId id = idByPnr.get(pnr);
        return id == null ? Optional.empty() : Optional.ofNullable(byId.get(id));
    }

    @Override
    public boolean existsByPnr(PNR pnr) {
        return pnr != null && idByPnr.containsKey(pnr);
    }

    @Override
    public List<Booking> findByPassengerId(PassengerId passengerId) {
        Contract.requireNonNull(passengerId, "passengerId");
        return byId.values().stream()
                .filter(b -> b.getPassenger().getPassengerId().equals(passengerId))
                .toList();
    }

    @Override
    public List<Booking> findByTrainId(TrainId trainId) {
        Contract.requireNonNull(trainId, "trainId");
        return byId.values().stream()
                .filter(b -> b.getTrain().getTrainId().equals(trainId))
                .toList();
    }

    @Override
    public List<Booking> findByStatus(BookingStatus status) {
        Contract.requireNonNull(status, "status");
        return byId.values().stream()
                .filter(b -> b.getStatus() == status)
                .toList();
    }

    @Override
    public List<Booking> findActiveBookings(TrainId trainId, LocalDate journeyDate) {
        Contract.requireNonNull(trainId, "trainId");
        Contract.requireNonNull(journeyDate, "journeyDate");
        return byId.values().stream()
                .filter(b -> b.isActive()
                        && b.getTrain().getTrainId().equals(trainId)
                        && b.getJourneyDate().equals(journeyDate))
                .toList();
    }

    @Override
    public List<Booking> findAll() {
        return Collections.unmodifiableList(new ArrayList<>(byId.values()));
    }

    @Override
    public boolean deleteById(BookingId id) {
        Contract.requireNonNull(id, "bookingId");
        Booking removed = byId.remove(id);
        if (removed != null) {
            idByPnr.remove(removed.getPnr());
            return true;
        }
        return false;
    }
}
