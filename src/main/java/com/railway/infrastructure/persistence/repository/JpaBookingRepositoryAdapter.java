package com.railway.infrastructure.persistence.repository;

import com.railway.domain.enums.BookingStatus;
import com.railway.domain.enums.SeatStatus;
import com.railway.domain.identifier.BookingId;
import com.railway.domain.identifier.PassengerId;
import com.railway.domain.identifier.SeatId;
import com.railway.domain.identifier.TicketId;
import com.railway.domain.identifier.TrainId;
import com.railway.domain.model.Booking;
import com.railway.domain.model.Passenger;
import com.railway.domain.model.Seat;
import com.railway.domain.model.Train;
import com.railway.domain.valueobject.PNR;
import com.railway.exception.DuplicateBookingException;
import com.railway.infrastructure.persistence.entity.BookingEntity;
import com.railway.infrastructure.persistence.entity.BookingSeatEntity;
import com.railway.infrastructure.persistence.entity.SeatEntity;
import com.railway.infrastructure.persistence.entity.TicketEntity;
import com.railway.infrastructure.persistence.jpa.BookingJpaRepository;
import com.railway.infrastructure.persistence.jpa.BookingSeatJpaRepository;
import com.railway.infrastructure.persistence.jpa.SeatJpaRepository;
import com.railway.infrastructure.persistence.jpa.TicketJpaRepository;
import com.railway.infrastructure.persistence.mapper.BookingMapper;
import com.railway.repository.BookingRepository;
import com.railway.repository.PassengerRepository;
import com.railway.repository.TrainRepository;
import com.railway.validation.Contract;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Repository
public class JpaBookingRepositoryAdapter implements BookingRepository {

    private final BookingJpaRepository bookingJpa;
    private final BookingSeatJpaRepository bookingSeatJpa;
    private final SeatJpaRepository seatJpa;
    private final TicketJpaRepository ticketJpa;
    private final PassengerRepository passengerRepository;
    private final TrainRepository trainRepository;
    private final BookingMapper mapper;

    public JpaBookingRepositoryAdapter(BookingJpaRepository bookingJpa,
                                       BookingSeatJpaRepository bookingSeatJpa,
                                       SeatJpaRepository seatJpa,
                                       TicketJpaRepository ticketJpa,
                                       PassengerRepository passengerRepository,
                                       TrainRepository trainRepository,
                                       BookingMapper mapper) {
        this.bookingJpa = bookingJpa;
        this.bookingSeatJpa = bookingSeatJpa;
        this.seatJpa = seatJpa;
        this.ticketJpa = ticketJpa;
        this.passengerRepository = passengerRepository;
        this.trainRepository = trainRepository;
        this.mapper = mapper;
    }

    @Override
    @Transactional
    public Booking save(Booking booking) {
        Contract.requireNonNull(booking, "booking");

        Optional<BookingEntity> pnrOwner = bookingJpa.findByPnr(booking.getPnr().value());
        if (pnrOwner.isPresent() && !pnrOwner.get().getBookingId().equals(booking.getBookingId().value())) {
            throw new DuplicateBookingException("Duplicate PNR detected: " + booking.getPnr());
        }

        // Ensure Passenger exists in DB (Part 1 may construct transient Passenger objects in requests)
        if (passengerRepository.findById(booking.getPassenger().getPassengerId()).isEmpty()) {
            passengerRepository.save(booking.getPassenger());
        }

        String bookingId = booking.getBookingId().value();
        BookingEntity entity = bookingJpa.findById(bookingId)
                .map(existing -> {
                    existing.updateState(
                            booking.getTotalFare().getAmountInPaise(),
                            booking.getStatus(),
                            booking.getCancelledAt(),
                            booking.getFailureReason()
                    );
                    return existing;
                })
                .orElseGet(() -> mapper.toNewEntity(booking));

        try {
            bookingJpa.saveAndFlush(entity);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateBookingException("Booking violates uniqueness constraint (PNR=" + booking.getPnr() + ")");
        }

        syncSeatAllocations(booking);
        if (booking.getStatus() == BookingStatus.CONFIRMED) {
            ensureTicketPersisted(booking);
        }

        return booking;
    }

    private void syncSeatAllocations(Booking booking) {
        String bookingId = booking.getBookingId().value();
        String trainId = booking.getTrain().getTrainId().value();
        Instant now = Instant.now();

        if (booking.isActive()) {
            List<BookingSeatEntity> existingLinks = bookingSeatJpa.findByBookingId(bookingId);
            Map<String, BookingSeatEntity> bySeatPk = existingLinks.stream()
                    .collect(Collectors.toMap(BookingSeatEntity::getSeatPk, Function.identity()));

            for (Seat seat : booking.getSelectedSeats()) {
                String seatPk = SeatEntity.buildPk(trainId, seat.getSeatId().value());
                BookingSeatEntity link = bySeatPk.get(seatPk);
                if (link == null) {
                    String key = BookingSeatEntity.buildAllocationKey(trainId, booking.getJourneyDate(), seatPk);
                    if (bookingSeatJpa.existsByActiveAllocationKey(key)) {
                        throw new DuplicateBookingException("Seat " + seat.getSeatId()
                                + " already has an active allocation for train "
                                + booking.getTrain().getTrainNumber() + " on " + booking.getJourneyDate());
                    }
                    try {
                        bookingSeatJpa.saveAndFlush(mapper.toSeatAllocationEntity(booking, seat, now));
                    } catch (DataIntegrityViolationException ex) {
                        throw new DuplicateBookingException("Concurrent duplicate seat allocation prevented for seat "
                                + seat.getSeatId() + " on " + booking.getJourneyDate());
                    }
                } else if (!link.isActive()) {
                    link.reactivate();
                    bookingSeatJpa.saveAndFlush(link);
                }

                SeatStatus targetSeatStatus = booking.getStatus() == BookingStatus.CONFIRMED
                        ? SeatStatus.BOOKED : SeatStatus.RESERVED;
                seatJpa.findById(seatPk).ifPresent(seatEntity -> {
                    if (seatEntity.getStatus() != targetSeatStatus) {
                        seatEntity.setStatus(targetSeatStatus);
                        seatJpa.save(seatEntity);
                    }
                });
            }
        } else {
            // CANCELLED or FAILED: release active booking_seats rows and restore seat inventory status
            List<BookingSeatEntity> activeLinks = bookingSeatJpa.findByBookingIdAndActiveTrue(bookingId);
            for (BookingSeatEntity link : activeLinks) {
                link.release(now);
                bookingSeatJpa.save(link);
                seatJpa.findById(link.getSeatPk()).ifPresent(seatEntity -> {
                    if (seatEntity.getStatus() != SeatStatus.AVAILABLE) {
                        seatEntity.setStatus(SeatStatus.AVAILABLE);
                        seatJpa.save(seatEntity);
                    }
                });
            }
        }
    }

    private void ensureTicketPersisted(Booking booking) {
        String bookingId = booking.getBookingId().value();
        if (ticketJpa.findByBookingId(bookingId).isPresent()) {
            return;
        }
        String seatCodes = booking.getSelectedSeats().stream()
                .map(s -> s.getSeatId().value())
                .collect(Collectors.joining(","));
        TicketEntity ticket = new TicketEntity(
                TicketId.generate().value(),
                bookingId,
                booking.getPnr().value(),
                booking.getPassenger().getFullName(),
                booking.getTrain().getTrainNumber(),
                booking.getTrain().getTrainName(),
                booking.getTrain().getSource().code(),
                booking.getTrain().getDestination().code(),
                booking.getTrain().getDepartureTime(),
                booking.getTrain().getArrivalTime(),
                booking.getTravelClass(),
                seatCodes,
                booking.getTotalFare().getAmountInPaise(),
                booking.getTotalFare().getCurrency().getCurrencyCode(),
                LocalDateTime.now()
        );
        ticketJpa.save(ticket);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Booking> findById(BookingId id) {
        Contract.requireNonNull(id, "bookingId");
        return bookingJpa.findById(id.value()).map(this::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Booking> findByPnr(PNR pnr) {
        Contract.requireNonNull(pnr, "pnr");
        return bookingJpa.findByPnr(pnr.value()).map(this::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsByPnr(PNR pnr) {
        return pnr != null && bookingJpa.existsByPnr(pnr.value());
    }

    @Override
    @Transactional(readOnly = true)
    public List<Booking> findByPassengerId(PassengerId passengerId) {
        Contract.requireNonNull(passengerId, "passengerId");
        return bookingJpa.findByPassengerIdOrderByBookingDateDesc(passengerId.value())
                .stream().map(this::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Booking> findByTrainId(TrainId trainId) {
        Contract.requireNonNull(trainId, "trainId");
        return bookingJpa.findByTrainIdOrderByBookingDateDesc(trainId.value())
                .stream().map(this::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Booking> findByStatus(BookingStatus status) {
        Contract.requireNonNull(status, "status");
        return bookingJpa.findByStatusOrderByBookingDateDesc(status)
                .stream().map(this::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Booking> findActiveBookings(TrainId trainId, LocalDate journeyDate) {
        Contract.requireNonNull(trainId, "trainId");
        Contract.requireNonNull(journeyDate, "journeyDate");
        return bookingJpa.findActiveBookings(trainId.value(), journeyDate)
                .stream().map(this::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Booking> findAll() {
        return bookingJpa.findAll().stream().map(this::toDomain).toList();
    }

    @Override
    @Transactional
    public boolean deleteById(BookingId id) {
        Contract.requireNonNull(id, "bookingId");
        if (!bookingJpa.existsById(id.value())) {
            return false;
        }
        bookingJpa.deleteById(id.value());
        return true;
    }

    private Booking toDomain(BookingEntity entity) {
        Passenger passenger = passengerRepository.findById(PassengerId.of(entity.getPassengerId()))
                .orElseThrow(() -> new IllegalStateException("Missing passenger " + entity.getPassengerId()));
        Train train = trainRepository.findById(TrainId.of(entity.getTrainId()))
                .orElseThrow(() -> new IllegalStateException("Missing train " + entity.getTrainId()));

        List<Seat> seats = new ArrayList<>();
        if (entity.getStatus().isActive()) {
            Set<String> activeSeatCodes = bookingSeatJpa.findByBookingIdAndActiveTrue(entity.getBookingId())
                    .stream().map(BookingSeatEntity::getSeatCode).collect(Collectors.toSet());
            for (String code : activeSeatCodes) {
                train.findSeat(SeatId.of(code)).ifPresent(seats::add);
            }
        }
        return mapper.toDomain(entity, passenger, train, seats);
    }
}
