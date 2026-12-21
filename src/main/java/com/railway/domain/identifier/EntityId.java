package com.railway.domain.identifier;

/**
 * Sealed root interface for all type-safe domain identifiers.
 * <p>
 * Using dedicated record types implementing this sealed interface guarantees at compile time
 * that different entity IDs (e.g., {@link BookingId} and {@link TrainId}) can never be
 * accidentally interchanged.
 */
public sealed interface EntityId permits PassengerId, TrainId, SeatId, BookingId, TicketId {

    /**
     * Returns the underlying non-blank identifier string.
     */
    String value();
}
