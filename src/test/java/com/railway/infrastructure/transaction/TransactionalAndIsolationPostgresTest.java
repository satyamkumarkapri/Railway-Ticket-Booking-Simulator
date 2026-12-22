package com.railway.infrastructure.transaction;

import com.railway.domain.enums.BookingStatus;
import com.railway.domain.enums.TravelClass;
import com.railway.domain.model.Booking;
import com.railway.domain.model.Passenger;
import com.railway.domain.valueobject.SeatPreference;
import com.railway.infrastructure.database.DatabaseIsolationDemoService;
import com.railway.infrastructure.support.AbstractPostgresIntegrationTest;
import com.railway.payment.outbox.OutboxRepository;
import com.railway.repository.BookingRepository;
import com.railway.repository.PassengerRepository;
import com.railway.repository.TrainRepository;
import com.railway.service.BookingConfirmation;
import com.railway.service.BookingRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class TransactionalAndIsolationPostgresTest extends AbstractPostgresIntegrationTest {

    @Autowired private TransactionalBookingOrchestrator orchestrator;
    @Autowired private DatabaseIsolationDemoService isolationDemoService;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private PassengerRepository passengerRepository;
    @Autowired private TrainRepository trainRepository;
    @Autowired private OutboxRepository outboxRepository;

    @Test
    void bookingTransactionRollsBackAllWritesAndOutboxEventsOnFailure() {
        Passenger pax = passengerRepository.findAll().getFirst();
        int bookingsBefore = bookingRepository.findAll().size();
        int outboxBefore = outboxRepository.findAll().size();
        long availableBefore = trainRepository.findByTrainNumber("12639").orElseThrow()
                .countAvailableSeats(TravelClass.CHAIR_CAR);

        assertThrows(TransactionalBookingOrchestrator.SimulatedTransactionRollbackException.class,
                () -> orchestrator.createBookingAndForceRollback(new BookingRequest(
                        "12639", TravelClass.CHAIR_CAR, 2, SeatPreference.any(), pax, LocalDate.now().plusDays(15))));

        assertEquals(bookingsBefore, bookingRepository.findAll().size());
        assertEquals(outboxBefore, outboxRepository.findAll().size());
        assertEquals(availableBefore, trainRepository.findByTrainNumber("12639").orElseThrow()
                .countAvailableSeats(TravelClass.CHAIR_CAR));
    }

    @Test
    void bookingAndCancellationTransactionsCommitAndEmitOutboxEvents() {
        Passenger pax = passengerRepository.findAll().getFirst();
        BookingConfirmation conf = orchestrator.createBookingAtomically(new BookingRequest(
                "12639", TravelClass.CHAIR_CAR, 2, SeatPreference.any(), pax, LocalDate.now().plusDays(16)));

        assertEquals(BookingStatus.CONFIRMED, conf.booking().getStatus());
        String bookingId = conf.booking().getBookingId().value();
        assertTrue(outboxRepository.findByAggregateId(bookingId).size() >= 2);

        Booking cancelled = orchestrator.cancelBookingAtomically(conf.booking().getPnr());
        assertEquals(BookingStatus.CANCELLED, cancelled.getStatus());
        assertTrue(outboxRepository.findByAggregateId(bookingId).stream()
                .anyMatch(e -> e.eventType().name().equals("BOOKING_CANCELLED")));
    }

    @Test
    void postgresqlIsolationLevelsAndAnomaliesBehaveAsExpected() {
        var report = isolationDemoService.runFullAnomalySuite();

        // 1. PostgreSQL READ UNCOMMITTED prevents dirty reads
        assertFalse(report.dirtyRead().dirtyReadOccurred());

        // 2. Non-repeatable read occurs in READ COMMITTED, prevented in REPEATABLE READ
        assertTrue(report.nonRepeatableRead().nonRepeatableOccurredInReadCommitted());
        assertTrue(report.nonRepeatableRead().consistentInRepeatableRead());

        // 3. Phantom read occurs in READ COMMITTED, prevented in PostgreSQL REPEATABLE READ MVCC
        assertTrue(report.phantomRead().phantomOccurredInReadCommitted());
        assertTrue(report.phantomRead().preventedInRepeatableRead());

        // 4. Lost update occurs in naive READ COMMITTED, fixed with FOR UPDATE
        assertTrue(report.lostUpdate().fixedByLocking());
        assertEquals(200L, report.lostUpdate().pessimisticLockedResult());

        // 5. Write skew occurs under snapshot REPEATABLE READ, fixed with parent row FOR UPDATE without SERIALIZABLE
        assertTrue(report.writeSkew().writeSkewOccurredUnderSnapshot());
        assertTrue(report.writeSkew().preventedWithoutSerializable());
    }
}
