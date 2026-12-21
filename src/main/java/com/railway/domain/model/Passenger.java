package com.railway.domain.model;

import com.railway.domain.enums.Gender;
import com.railway.domain.identifier.PassengerId;
import com.railway.domain.valueobject.ContactNumber;
import com.railway.exception.PassengerValidationException;
import com.railway.validation.Contract;
import com.railway.validation.Validators;

import java.util.Objects;

/**
 * Domain Entity representing a railway passenger.
 * <p>
 * <b>Object Invariants:</b>
 * <ul>
 *     <li>{@code passengerId} cannot be null.</li>
 *     <li>{@code fullName} cannot be null or blank and must satisfy name validation rules (2-80 chars).</li>
 *     <li>{@code age} must be within [{@value Validators#MIN_PASSENGER_AGE}, {@value Validators#MAX_PASSENGER_AGE}].</li>
 *     <li>{@code gender} cannot be null.</li>
 *     <li>{@code contactNumber} cannot be null and must be a valid normalized 10-digit mobile number.</li>
 * </ul>
 * Entity equality is based strictly on {@link PassengerId}.
 */
public class Passenger {

    private final PassengerId passengerId;
    private String fullName;
    private int age;
    private Gender gender;
    private ContactNumber contactNumber;

    public Passenger(PassengerId passengerId,
                     String fullName,
                     int age,
                     Gender gender,
                     ContactNumber contactNumber) {
        if (passengerId == null) {
            throw new PassengerValidationException("Passenger ID cannot be null");
        }
        this.passengerId = passengerId;
        updateDetails(fullName, age, gender, contactNumber);
        checkInvariants();
    }

    /**
     * Tell-don't-ask domain operation to update passenger profile details atomically.
     */
    public final void updateDetails(String fullName, int age, Gender gender, ContactNumber contactNumber) {
        if (!Validators.isValidName(fullName)) {
            throw new PassengerValidationException(
                    "Full name must be 2-80 characters and contain only letters, spaces, dots, hyphens or apostrophes");
        }
        if (!Validators.isValidAge(age)) {
            throw new PassengerValidationException(
                    "Passenger age must be between " + Validators.MIN_PASSENGER_AGE
                            + " and " + Validators.MAX_PASSENGER_AGE + ", got: " + age);
        }
        if (gender == null) {
            throw new PassengerValidationException("Passenger gender cannot be null");
        }
        if (contactNumber == null) {
            throw new PassengerValidationException("Contact number cannot be null");
        }

        this.fullName = fullName.trim();
        this.age = age;
        this.gender = gender;
        this.contactNumber = contactNumber;
        checkInvariants();
    }

    private void checkInvariants() {
        Contract.checkInvariant(passengerId != null, "PassengerId must not be null");
        Contract.checkInvariant(Validators.isValidName(fullName), "Passenger fullName must remain valid");
        Contract.checkInvariant(Validators.isValidAge(age), "Passenger age must remain in valid range");
        Contract.checkInvariant(gender != null, "Passenger gender must not be null");
        Contract.checkInvariant(contactNumber != null, "Passenger contactNumber must not be null");
    }

    public PassengerId getPassengerId() {
        return passengerId;
    }

    public String getFullName() {
        return fullName;
    }

    public int getAge() {
        return age;
    }

    public Gender getGender() {
        return gender;
    }

    public ContactNumber getContactNumber() {
        return contactNumber;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Passenger passenger)) {
            return false;
        }
        return passengerId.equals(passenger.passengerId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(passengerId);
    }

    @Override
    public String toString() {
        return fullName + " (" + passengerId + ", Age " + age + ", " + gender.getDisplayName() + ")";
    }
}
