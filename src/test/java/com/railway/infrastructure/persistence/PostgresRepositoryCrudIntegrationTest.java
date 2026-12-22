package com.railway.infrastructure.persistence;

import com.railway.domain.enums.BookingStatus;
import com.railway.domain.enums.Gender;
import com.railway.domain.enums.TravelClass;
import com.railway.domain.identifier.BookingId;
import com.railway.domain.identifier.PassengerId;
import com.railway.domain.model.Booking;
import com.railway.domain.model.Passenger;
import com.railway.domain.model.Seat;
import com.railway.domain.model.Train;
import com.railway.domain.valueobject.ContactNumber;
import com.railway.domain.valueobject.Money;
import com.railway.domain.valueobject.PNR;
import com.railway.domain.valueobject.SeatPreference;
import com.railway.exception.DuplicateBookingException;
import com.railway.infrastructure.monitoring.RailwayHealthIndicator;
import com.railway.infrastructure.persistence.dto.SeatInventoryDto;
import com.railway.infrastructure.persistence.dto.TransactionHistoryDto;
import com.railway.infrastructure.persistence.repository.SeatInventoryRepository;
import com.railway.infrastructure.persistence.repository.TransactionHistoryRepository;
import com.railway.infrastructure.support.AbstractPostgresIntegrationTest;
import com.railway.payment.domain.enums.PaymentMethod;
import com.railway.payment.domain.enums.PaymentStatus;
import com.railway.payment.domain.model.Payment;
import com.railway.payment.domain.model.Refund;
import com.railway.payment.domain.valueobject.IdempotencyKey;
import com.railway.payment.domain.valueobject.PaymentId;
import com.railway.payment.domain.valueobject.RefundId;
import com.railway.payment.domain.valueobject.TransactionReference;
import com.railway.payment.repository.PaymentRepository;
import com.railway.payment.repository.RefundRepository;
import com.railway.repository.BookingRepository;
import com.railway.repository.PassengerRepository;
import com.railway.repository.TrainRepository;
import com.railway.service.BookingConfirmation;
import com.railway.service.BookingRequest;
import com.railway.service.BookingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.actuate.health.Status;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class PostgresRepositoryCrudIntegrationTest extends AbstractPostgresIntegrationTest {

    @Autowired private DataSource dataSource;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private RailwayHealthIndicator healthIndicator;
    @Autowired private PassengerRepository passengerRepository;
    @Autowired private TrainRepository trainRepository;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private RefundRepository refundRepository;
    @Autowired private SeatInventoryRepository seatInventoryRepository;
    @Autowired private TransactionHistoryRepository transactionHistoryRepository;
    @Autowired private BookingService bookingService;

    @Test
    void databaseConnectionHealthAndFlywaySeededDataWork() throws Exception {
        try (Connection conn = dataSource.getConnection()) {
            assertTrue(conn.getMetaData().getDatabaseProductName().toLowerCase().contains("postgres"));
        }
        assertEquals(Status.UP, healthIndicator.health().getStatus());
        assertTrue(trainRepository.findAll().size() >= 5);
        assertTrue(trainRepository.findByRoute("NDLS", "CSMT").stream()
                .anyMatch(t -> t.getTrainNumber().equals("12952")));
    }

    @Test
    void repositoryCrudAcrossPassengerBookingPaymentRefundAndLedger() {
        String mobile = "9" + String.format("%09d", Math.abs(UUID.randomUUID().hashCode()) % 1_000_000_000);
        Passenger passenger = new Passenger(
                PassengerId.generate(), "Kiran Rao", 31, Gender.FEMALE, ContactNumber.of(mobile));
        Passenger savedPax = passengerRepository.save(passenger);
        assertTrue(passengerRepository.findById(savedPax.getPassengerId()).isPresent());

        BookingConfirmation confirmation = bookingService.bookTicket(new BookingRequest(
                "12952", TravelClass.THIRD_AC, 1, SeatPreference.any(), savedPax, LocalDate.now().plusDays(5)));
        Booking booking = confirmation.booking();
        assertEquals(BookingStatus.CONFIRMED, booking.getStatus());
        assertTrue(bookingRepository.findByPnr(booking.getPnr()).isPresent());
        assertFalse(bookingRepository.findByPassengerId(savedPax.getPassengerId()).isEmpty());

        List<SeatInventoryDto> inventory = seatInventoryRepository.findSeatInventory(booking.getTrain().getTrainId());
        assertEquals(28, inventory.size());

        Instant now = Instant.now();
        Payment payment = Payment.initiate(
                booking.getBookingId(),
                booking.getTotalFare(),
                PaymentMethod.UPI,
                "kiran@upi",
                IdempotencyKey.generate(),
                "fp-" + UUID.randomUUID(),
                now
        );
        payment.markProcessing(null, now);
        payment.markSuccess(TransactionReference.generate("GW"), now);
        Payment savedPayment = paymentRepository.save(payment);
        assertEquals(PaymentStatus.SUCCESS, paymentRepository.findById(savedPayment.getPaymentId()).orElseThrow().getStatus());

        Refund refund = new Refund(
                RefundId.generate(),
                savedPayment.getPaymentId(),
                booking.getBookingId(),
                IdempotencyKey.generate(),
                "rfp-" + UUID.randomUUID(),
                Money.ofPaise(10000L),
                Money.ofPaise(1000L),
                Money.ofPaise(9000L),
                true,
                "Partial test refund",
                now
        );
        Refund savedRefund = refundRepository.save(refund);
        assertTrue(refundRepository.findByPaymentId(savedPayment.getPaymentId()).stream()
                .anyMatch(r -> r.getRefundId().equals(savedRefund.getRefundId())));

        transactionHistoryRepository.record(new TransactionHistoryDto(
                "TXN-" + UUID.randomUUID().toString().substring(0, 8),
                booking.getBookingId().value(),
                savedPayment.getPaymentId().value(),
                null,
                "PAYMENT_CAPTURE",
                booking.getTotalFare().getAmountInPaise(),
                "INR",
                savedPayment.getTransactionReference().value(),
                "SUCCESS",
                "CORR-TEST",
                now
        ));
        assertFalse(transactionHistoryRepository.findByBookingId(booking.getBookingId()).isEmpty());
    }

    @Test
    void enforcesUniquePnrAndDatabaseCheckConstraints() {
        Passenger pax = passengerRepository.findAll().getFirst();
        Train train = trainRepository.findByTrainNumber("12302").orElseThrow();
        List<Seat> seats = train.getAvailableSeatsByClass(TravelClass.THIRD_AC).subList(0, 1);
        seats.forEach(Seat::reserve);

        PNR sharedPnr = PNR.of("DUPPNR1234");
        if (bookingRepository.existsByPnr(sharedPnr)) {
            sharedPnr = PNR.of("DUPPNR9876");
        }
        Booking first = Booking.createPending(
                BookingId.generate(), sharedPnr, pax, train, TravelClass.THIRD_AC,
                LocalDate.now().plusDays(11), seats, Money.ofRupees(2240));
        first.confirm();
        bookingRepository.save(first);

        List<Seat> otherSeats = train.getAvailableSeatsByClass(TravelClass.THIRD_AC).subList(1, 2);
        otherSeats.forEach(Seat::reserve);
        Booking duplicatePnrBooking = Booking.createPending(
                BookingId.generate(), sharedPnr, pax, train, TravelClass.THIRD_AC,
                LocalDate.now().plusDays(12), otherSeats, Money.ofRupees(2240));
        duplicatePnrBooking.confirm();

        assertThrows(DuplicateBookingException.class, () -> bookingRepository.save(duplicatePnrBooking));

        // Direct SQL check constraint violation test (negative age / negative fare)
        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "INSERT INTO passengers (passenger_id, full_name, age, gender, contact_number) VALUES (?, ?, ?, ?, ?)",
                "PAS-BAD-1", "Invalid Age", 0, "MALE", "9000000001"));
    }
}
