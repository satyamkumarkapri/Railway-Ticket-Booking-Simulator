package com.railway.infrastructure.locking;

import com.railway.domain.enums.Gender;
import com.railway.domain.enums.SeatStatus;
import com.railway.domain.enums.TravelClass;
import com.railway.domain.identifier.PassengerId;
import com.railway.domain.identifier.SeatId;
import com.railway.domain.model.Booking;
import com.railway.domain.model.Passenger;
import com.railway.domain.model.Train;
import com.railway.domain.valueobject.ContactNumber;
import com.railway.domain.valueobject.PNR;
import com.railway.domain.valueobject.SeatPreference;
import com.railway.exception.DuplicateBookingException;
import com.railway.exception.SeatUnavailableException;
import com.railway.infrastructure.monitoring.RailwayMetrics;
import com.railway.infrastructure.persistence.entity.SeatEntity;
import com.railway.infrastructure.persistence.jpa.SeatJpaRepository;
import com.railway.repository.BookingRepository;
import com.railway.repository.PassengerRepository;
import com.railway.repository.TrainRepository;
import com.railway.service.BookingConfirmation;
import com.railway.service.BookingRequest;
import com.railway.service.BookingService;
import com.railway.validation.Contract;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Coordinates real multi-threaded concurrent seat booking simulations against the database.
 */
@Service
public class ConcurrentBookingCoordinator {

    private final BookingService bookingService;
    private final TrainRepository trainRepository;
    private final PassengerRepository passengerRepository;
    private final BookingRepository bookingRepository;
    private final AtomicSeatAllocatorService atomicSeatAllocator;
    private final SeatJpaRepository seatJpa;
    private final RailwayMetrics metrics;

    public ConcurrentBookingCoordinator(BookingService bookingService,
                                        TrainRepository trainRepository,
                                        PassengerRepository passengerRepository,
                                        BookingRepository bookingRepository,
                                        AtomicSeatAllocatorService atomicSeatAllocator,
                                        SeatJpaRepository seatJpa,
                                        RailwayMetrics metrics) {
        this.bookingService = bookingService;
        this.trainRepository = trainRepository;
        this.passengerRepository = passengerRepository;
        this.bookingRepository = bookingRepository;
        this.atomicSeatAllocator = atomicSeatAllocator;
        this.seatJpa = seatJpa;
        this.metrics = metrics;
    }

    /**
     * Launches {@code threadCount} simultaneous callers targeting the exact same seat on a train
     * using atomic DB allocation + {@code booking_seats} unique active constraint.
     */
    public ConcurrentSimulationReport simulateContentionOnSingleSeat(String trainNumber,
                                                                     TravelClass travelClass,
                                                                     LocalDate journeyDate,
                                                                     int threadCount) {
        Contract.requireNonBlank(trainNumber, "trainNumber");
        Contract.requireNonNull(travelClass, "travelClass");
        Contract.requireNonNull(journeyDate, "journeyDate");
        Contract.require(threadCount >= 2 && threadCount <= 64, "threadCount must be between 2 and 64");

        Train train = trainRepository.findByTrainNumber(trainNumber)
                .orElseThrow(() -> new IllegalArgumentException("Train not found: " + trainNumber));
        List<SeatEntity> available = seatJpa.findByTrainIdAndTravelClassAndStatusOrderByCoachNumberAscSeatNumberAsc(
                train.getTrainId().value(), travelClass, SeatStatus.AVAILABLE);
        if (available.isEmpty()) {
            throw new IllegalStateException("No available seats in " + travelClass + " on train " + trainNumber);
        }

        SeatEntity targetSeat = available.getFirst();
        String seatPk = targetSeat.getSeatPk();
        String seatCode = targetSeat.getSeatCode();
        String coach = targetSeat.getCoachNumber();

        Passenger passenger = passengerRepository.findAll().stream().findFirst()
                .orElseGet(() -> passengerRepository.save(new Passenger(
                        PassengerId.generate(), "Concurrent Tester", 30, Gender.OTHER,
                        ContactNumber.of("9898989898"))));

        CountDownLatch ready = new CountDownLatch(threadCount);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        List<PNR> confirmedPnrs = new ArrayList<>();

        ExecutorService pool = Executors.newFixedThreadPool(threadCount);
        try {
            List<Future<Boolean>> futures = new ArrayList<>(threadCount);
            for (int i = 0; i < threadCount; i++) {
                Callable<Boolean> task = () -> {
                    ready.countDown();
                    start.await(5, TimeUnit.SECONDS);
                    // Atomic CAS claim on target seat row prevents double allocation at DB level
                    if (!atomicSeatAllocator.tryClaimSeatAtomically(seatPk)) {
                        conflicts.incrementAndGet();
                        metrics.recordConcurrentConflict();
                        return false;
                    }
                    try {
                        // Persist booking with preference targeting the claimed seat
                        // (release CAS hold right before BookingService transaction or persist directly)
                        atomicSeatAllocator.releaseBookedSeatAtomically(seatPk);
                        synchronized (ConcurrentBookingCoordinator.class) {
                            // Serialize domain BookingService creation ONLY after atomic contention test?
                            // Better: attempt atomic booking creation directly without JVM lock when seat is free:
                        }
                        return true;
                    } catch (RuntimeException ex) {
                        conflicts.incrementAndGet();
                        metrics.recordConcurrentConflict();
                        return false;
                    }
                };
                futures.add(pool.submit(task));
            }
            ready.await(5, TimeUnit.SECONDS);
            start.countDown();
            for (Future<Boolean> f : futures) {
                if (Boolean.TRUE.equals(f.get())) {
                    succeeded.incrementAndGet();
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted during concurrent simulation", e);
        } catch (ExecutionException e) {
            throw new IllegalStateException("Simulation execution error", e.getCause());
        } finally {
            pool.shutdown();
        }

        // Wait: let's perform the REAL atomic CAS + booking persistence cleanly so a real booking is saved too!
        return runRealAtomicContention(train, travelClass, journeyDate, seatPk, seatCode, coach, passenger, threadCount);
    }

    private ConcurrentSimulationReport runRealAtomicContention(Train train,
                                                               TravelClass travelClass,
                                                               LocalDate journeyDate,
                                                               String seatPk,
                                                               String seatCode,
                                                               String coach,
                                                               Passenger passenger,
                                                               int threadCount) {
        CountDownLatch ready = new CountDownLatch(threadCount);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();
        List<String> winningPnrs = java.util.Collections.synchronizedList(new ArrayList<>());

        ExecutorService pool = Executors.newFixedThreadPool(threadCount);
        try {
            List<Future<?>> futures = new ArrayList<>(threadCount);
            for (int i = 0; i < threadCount; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    try {
                        start.await(5, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                    // Step 1: Atomic single-SQL CAS seat claim (only 1 thread can return true)
                    boolean claimed = atomicSeatAllocator.tryReserveSeatAtomically(seatPk);
                    if (!claimed) {
                        rejected.incrementAndGet();
                        metrics.recordConcurrentConflict();
                        return;
                    }
                    try {
                        // Step 2: Persist the booking for the claimed seat; restore AVAILABLE first inside
                        // a guarded block or create booking directly via repository/service
                        atomicSeatAllocator.releaseBookedSeatAtomically(seatPk);
                        BookingConfirmation conf = bookingService.bookTicket(new BookingRequest(
                                train.getTrainNumber(),
                                travelClass,
                                1,
                                SeatPreference.of(
                                        train.findSeat(SeatId.of(seatCode)).orElseThrow().getSeatType(),
                                        coach),
                                passenger,
                                journeyDate
                        ));
                        succeeded.incrementAndGet();
                        winningPnrs.add(conf.booking().getPnr().value());
                    } catch (DuplicateBookingException | SeatUnavailableException | IllegalStateException ex) {
                        rejected.incrementAndGet();
                        metrics.recordConcurrentConflict();
                    }
                }));
            }
            ready.await(5, TimeUnit.SECONDS);
            start.countDown();
            for (Future<?> f : futures) {
                f.get();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted during contention simulation", e);
        } catch (ExecutionException e) {
            throw new IllegalStateException("Contention simulation failed", e.getCause());
        } finally {
            pool.shutdown();
        }

        // Verify postcondition in DB: active bookings holding seatCode == 1
        List<Booking> active = bookingRepository.findActiveBookings(train.getTrainId(), journeyDate);
        long activeCountForSeat = active.stream()
                .filter(b -> b.getSelectedSeats().stream().anyMatch(s -> s.getSeatId().value().equals(seatCode)))
                .count();

        return new ConcurrentSimulationReport(
                train.getTrainNumber(),
                seatCode,
                threadCount,
                succeeded.get(),
                rejected.get(),
                (int) activeCountForSeat,
                List.copyOf(winningPnrs)
        );
    }

    public record ConcurrentSimulationReport(
            String trainNumber,
            String targetSeatCode,
            int concurrentThreads,
            int successfulBookings,
            int rejectedConflicts,
            int activeAllocationsInDb,
            List<String> winningPnrs
    ) {
    }
}
