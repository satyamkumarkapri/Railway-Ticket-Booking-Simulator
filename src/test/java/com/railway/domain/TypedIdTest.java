package com.railway.domain;

import com.railway.domain.identifier.BookingId;
import com.railway.domain.identifier.EntityId;
import com.railway.domain.identifier.PassengerId;
import com.railway.domain.identifier.SeatId;
import com.railway.domain.identifier.TicketId;
import com.railway.domain.identifier.TrainId;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TypedIdTest {

    @Test
    void sameTypeIdsWithSameValueAreEqual() {
        assertEquals(BookingId.of("BKG-1"), BookingId.of("BKG-1"));
        assertEquals(TrainId.of("TRN-1"), TrainId.of("TRN-1"));
        assertEquals(PassengerId.of("PAS-1"), PassengerId.of("PAS-1"));
        assertEquals(SeatId.of("B1", 4), SeatId.of("b1-4"));
        assertEquals(TicketId.of("TKT-1"), TicketId.of("TKT-1"));
    }

    @Test
    void differentIdTypesWithSameStringValueAreNeverEqual() {
        EntityId bookingId = BookingId.of("ID-123");
        EntityId trainId = TrainId.of("ID-123");
        EntityId passengerId = PassengerId.of("ID-123");

        assertNotEquals(bookingId, trainId);
        assertNotEquals(bookingId, passengerId);
        assertNotEquals(trainId, passengerId);
    }

    @Test
    void rejectBlankOrNullIdValues() {
        assertThrows(IllegalArgumentException.class, () -> BookingId.of("   "));
        assertThrows(IllegalArgumentException.class, () -> TrainId.of(null));
        assertThrows(IllegalArgumentException.class, () -> SeatId.of("B1", 0));
    }
}
