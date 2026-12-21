package com.railway.domain;

import com.railway.domain.enums.Gender;
import com.railway.domain.identifier.PassengerId;
import com.railway.domain.model.Passenger;
import com.railway.domain.valueobject.ContactNumber;
import com.railway.exception.PassengerValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class PassengerTest {

    @Test
    void createValidPassenger() {
        PassengerId id = PassengerId.of("PAS-1");
        Passenger passenger = new Passenger(id, "Aarav Sharma", 28, Gender.MALE, ContactNumber.of("+91 9876543210"));

        assertEquals(id, passenger.getPassengerId());
        assertEquals("Aarav Sharma", passenger.getFullName());
        assertEquals(28, passenger.getAge());
        assertEquals(Gender.MALE, passenger.getGender());
        assertEquals("9876543210", passenger.getContactNumber().value());
    }

    @Test
    void rejectNullPassengerId() {
        assertThrows(PassengerValidationException.class, () ->
                new Passenger(null, "Aarav Sharma", 28, Gender.MALE, ContactNumber.of("9876543210")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "A", "John123"})
    void rejectInvalidName(String invalidName) {
        assertThrows(PassengerValidationException.class, () ->
                new Passenger(PassengerId.generate(), invalidName, 25, Gender.FEMALE, ContactNumber.of("9876543210")));
    }

    @ParameterizedTest
    @ValueSource(ints = {-5, 0, 121, 200})
    void rejectInvalidAge(int invalidAge) {
        assertThrows(PassengerValidationException.class, () ->
                new Passenger(PassengerId.generate(), "Priya Nair", invalidAge, Gender.FEMALE, ContactNumber.of("9876543210")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "12345", "5876543210", "98765abcde", "98765432101"})
    void rejectInvalidContactNumber(String invalidPhone) {
        assertThrows(PassengerValidationException.class, () -> ContactNumber.of(invalidPhone));
    }

    @Test
    void entityEqualityUsesPassengerIdOnly() {
        PassengerId id = PassengerId.of("PAS-SAME");
        Passenger p1 = new Passenger(id, "Alice", 25, Gender.FEMALE, ContactNumber.of("9876543210"));
        Passenger p2 = new Passenger(id, "Alice Updated", 26, Gender.FEMALE, ContactNumber.of("9123456789"));

        assertEquals(p1, p2);
        assertEquals(p1.hashCode(), p2.hashCode());
    }
}
