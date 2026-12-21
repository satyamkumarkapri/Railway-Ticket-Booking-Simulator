package com.railway.payment.saga;

import com.railway.domain.model.Booking;
import com.railway.payment.domain.model.Payment;
import com.railway.validation.Contract;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Runtime state snapshot for a single Booking-Payment Saga execution.
 */
public class BookingPaymentSagaContext {

    private final Booking booking;
    private final List<String> auditTrail = new ArrayList<>();
    private SagaState state = SagaState.BOOKING_CREATED;
    private Payment payment;
    private String lastMessage;

    public BookingPaymentSagaContext(Booking booking) {
        this.booking = Contract.requireNonNull(booking, "booking");
        auditTrail.add("BOOKING_CREATED: " + booking.getBookingId() + " (" + booking.getPnr() + ")");
    }

    public void transitionTo(SagaState nextState, String note) {
        this.state = Contract.requireNonNull(nextState, "nextState");
        this.lastMessage = note;
        auditTrail.add(nextState.name() + (note != null && !note.isBlank() ? ": " + note : ""));
    }

    public Booking getBooking() {
        return booking;
    }

    public SagaState getState() {
        return state;
    }

    public Payment getPayment() {
        return payment;
    }

    public void setPayment(Payment payment) {
        this.payment = payment;
    }

    public String getLastMessage() {
        return lastMessage;
    }

    public List<String> getAuditTrail() {
        return Collections.unmodifiableList(auditTrail);
    }
}
