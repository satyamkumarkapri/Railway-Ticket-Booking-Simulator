package com.railway.repository;

import com.railway.domain.identifier.PassengerId;
import com.railway.domain.model.Passenger;
import com.railway.domain.valueobject.ContactNumber;

import java.util.Optional;

/**
 * Repository contract for {@link Passenger} entities.
 */
public interface PassengerRepository extends Repository<Passenger, PassengerId> {

    /**
     * Finds a passenger by their normalized contact number.
     */
    Optional<Passenger> findByContactNumber(ContactNumber contactNumber);
}
