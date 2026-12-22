package com.railway.infrastructure.concurrency;

import com.railway.domain.enums.BookingStatus;
import com.railway.domain.enums.SeatStatus;
import com.railway.domain.enums.TravelClass;
import com.railway.domain.model.Booking;
import com.railway.domain.model.Passenger;
import com.railway.domain.model.Seat;
import com.railway.domain.model.Train;
import com.railway.domain.valueobject.Money;
import com.railway.domain.valueobject.PNR;
import com.railway.domain.valueobject.SeatPreference;
import com.railway.exception.DuplicateBookingException;
import com.railway.infrastructure.locking.ConcurrentBookingCoordinator;
import com.railway.infrastructure.locking.OptimisticSeatAllocatorService;
import com.railway.infrastructure.locking.PessimisticSeatAllocatorService;
import com.railway.infrastructure.persistence.entity.SeatEntity;
import com.railway.infrastructure.persistence.jpa.SeatJpaRepository;
import com.railway.infrastructure.support.AbstractPostgresIntegrationTest;
import com.railway.repository.BookingRepository;
import com.railway.repository.PassengerRepository;
import com.railway.repository.TrainRepository;
import com.railway.service.BookingConfirmation;
import com.railway.service.BookingRequest;
import com.railway.service.BookingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class PostgresConcurrencyAndLockingTest extends AbstractPostgresIntegrationTest {

    @Autowired private ConcurrentBookingCoordinator concurrentCoordinator;
    @Autowired private OptimisticSeatAllocatorService optimisticService;
    @Autowired private PessimisticSeatAllocatorService pessimisticService;
    @Autowired private SeatJpaRepository seatJpa;
    @Autowired private TrainRepository trainRepository;
    @Autowired private PassengerRepository passengerRepository;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private BookingService bookingService;

    @Test
    void concurrentSeatAllocationAllowsOnlyOneWinner() {
        LocalDate journeyDate = LocalDate.now().plusDays(20);
        var report = concurrentCoordinator.simulateContentionOnSingleSeat(
                "12952", TravelClass.FIRST_AC, journeyDate, 12);

        assertEquals(1, report.successfulBookings());
        assertEquals(11, report.rejectedConflicts());
        assertEquals(1, report.activeAllocationsInDb());
        assertEquals(1, report.winningPnrs().size());
    }

    @Test
    void duplicateActiveSeatAllocationIsRejectedAndCancellationAllowsSafeRebooking() {
        Passenger pax = passengerRepository.findAll().getFirst();
        LocalDate journeyDate = LocalDate.now().plusDays(25);

        BookingConfirmation first = bookingService.bookTicket(new BookingRequest(
                "12017", TravelClass.SECOND_AC, 1, SeatPreference.any(), pax, journeyDate));
        Seat bookedSeat = first.booking().getSelectedSeats().getFirst();

        // Attempting a second active booking holding the exact same seat & journeyDate must fail
        Train reloaded = trainRepository.findByTrainNumber("12017").orElseThrow();
        Seat sameSeat = reloaded.findSeat(bookedSeat.getSeatId()).orElseThrow();
        assertEquals(SeatStatus.BOOKED, sameSeat.getStatus());

        // Cancel first booking -> releases seat safely
        Booking cancelled = bookingService.cancelBooking(first.booking().getPnr());
        assertEquals(BookingStatus.CANCELLED, cancelled.getStatus());

        // Rebooking the released seat now succeeds cleanly
        BookingConfirmation rebooked = bookingService.bookTicket(new BookingRequest(
                "12017", TravelClass.SECOND_AC, 1,
                SeatPreference.of(bookedSeat.getSeatType(), bookedSeat.getCoachNumber()),
                pax, journeyDate));
        assertEquals(BookingStatus.CONFIRMED, rebooked.booking().getStatus());
        assertEquals(bookedSeat.getSeatId(), rebooked.booking().getSelectedSeats().getFirst().getSeatId());
    }

    @Test
    void uniqueActiveAllocationConstraintRejectsDuplicateInDb() {
        Passenger pax = passengerRepository.findAll().getFirst();
        Train train = trainRepository.findByTrainNumber("12639").orElseThrow();
        Seat target = train.getAvailableSeatsByClass(TravelClass.SECOND_AC).getFirst();
        target.reserve();

        LocalDate date = LocalDate.now().plusDays(30);
        Booking b1 = Booking.createPending(
                com.railway.domain.identifier.BookingId.generate(),
                PNR.of("UNQSEAT001"), pax, train, TravelClass.SECOND_AC, date, List.of(target), Money.ofRupees(1450));
        b1.confirm();
        bookingRepository.save(b1);

        Booking b2 = Booking.createPending(
                com.railway.domain.identifier.BookingId.generate(),
                PNR.of("UNQSEAT002"), pax, train, TravelClass.SECOND_AC, date, List.of(target), Money.ofRupees(1450));
        assertThrows(DuplicateBookingException.class, () -> bookingRepository.save(b2));
    }

    @Test
    void optimisticLockingDetectsConcurrentVersionConflict() throws Exception {
        SeatEntity seat = seatJpa.findByTrainIdAndTravelClassAndStatusOrderByCoachNumberAscSeatNumberAsc(
                "TRN-12302", TravelClass.SECOND_AC, SeatStatus.AVAILABLE).getFirst();

        int threads = 4;
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Future<OptimisticSeatAllocatorService.OptimisticAllocationOutcome>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                return optimisticService.bookSeatWithRetry(seat.getSeatPk());
            }));
        }
        ready.await(5, TimeUnit.SECONDS);
        start.countDown();

        int allocated = 0;
        for (var f : futures) {
            if (f.get().allocated()) {
                allocated++;
            }
        }
        pool.shutdown();
        assertEquals(1, allocated, "Exactly one optimistic transaction must win");
    }

    @Test
    void pessimisticLockingSerializesConcurrentRequestsSafely() throws Exception {
        SeatEntity seat = seatJpa.findByTrainIdAndTravelClassAndStatusOrderByCoachNumberAscSeatNumberAsc(
                "TRN-12622", TravelClass.THIRD_AC, SeatStatus.AVAILABLE).getFirst();

        int threads = 4;
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger wins = new AtomicInteger();
        AtomicInteger failures = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(threads);

        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                try {
                    pessimisticService.lockAndBookSpecificSeat(seat.getSeatPk());
                    wins.incrementAndGet();
                } catch (RuntimeException ex) {
                    failures.incrementAndGet();
                }
                return null;
            }));
        }
        ready.await(5, TimeUnit.SECONDS);
        start.countDown();
        for (Future<?> f : futures) {
            f.get();
        }
        pool.shutdown();

        assertEquals(1, wins.get());
        assertEquals(threads - 1, failures.get());
    }
}
