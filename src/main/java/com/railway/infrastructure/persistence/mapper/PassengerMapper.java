package com.railway.infrastructure.persistence.mapper;

import com.railway.domain.identifier.PassengerId;
import com.railway.domain.model.Passenger;
import com.railway.domain.valueobject.ContactNumber;
import com.railway.infrastructure.persistence.entity.PassengerEntity;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class PassengerMapper {

    public Passenger toDomain(PassengerEntity entity) {
        return new Passenger(
                PassengerId.of(entity.getPassengerId()),
                entity.getFullName(),
                entity.getAge(),
                entity.getGender(),
                ContactNumber.of(entity.getContactNumber())
        );
    }

    public PassengerEntity toEntity(Passenger passenger) {
        return new PassengerEntity(
                passenger.getPassengerId().value(),
                passenger.getFullName(),
                passenger.getAge(),
                passenger.getGender(),
                passenger.getContactNumber().value(),
                Instant.now()
        );
    }
}
