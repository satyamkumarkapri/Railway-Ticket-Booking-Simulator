package com.railway.infrastructure.persistence.jpa;

import com.railway.infrastructure.persistence.entity.PassengerEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PassengerJpaRepository extends JpaRepository<PassengerEntity, String> {

    Optional<PassengerEntity> findByContactNumber(String contactNumber);
}
