package com.railway.service;

import com.railway.domain.model.Booking;
import com.railway.domain.model.Ticket;
import com.railway.validation.Contract;

/**
 * Result returned when a booking completes successfully.
 */
public record BookingConfirmation(Booking booking, Ticket ticket, String allocationNote) {
    public BookingConfirmation {
        Contract.requireNonNull(booking, "booking");
        Contract.requireNonNull(ticket, "ticket");
        allocationNote = allocationNote == null ? "" : allocationNote;
    }
}
