package com.railway.domain.identifier;

import com.railway.validation.Contract;

import java.util.UUID;

/**
 * Strongly typed, immutable identifier for a generated Ticket.
 * <p>
 * Invariant: {@code value} is never null or blank.
 */
public record TicketId(String value) implements EntityId {

    public TicketId {
        value = Contract.requireNonBlank(value, "TicketId value");
    }

    public static TicketId of(String value) {
        return new TicketId(value);
    }

    public static TicketId generate() {
        return new TicketId("TKT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
    }

    @Override
    public String toString() {
        return value;
    }
}
