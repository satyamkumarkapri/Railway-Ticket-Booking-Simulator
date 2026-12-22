package com.railway.infrastructure.persistence.jpa;

import com.railway.infrastructure.persistence.entity.StationEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StationJpaRepository extends JpaRepository<StationEntity, String> {
}
