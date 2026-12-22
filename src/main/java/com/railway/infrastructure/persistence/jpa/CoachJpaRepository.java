package com.railway.infrastructure.persistence.jpa;

import com.railway.infrastructure.persistence.entity.CoachEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CoachJpaRepository extends JpaRepository<CoachEntity, String> {

    List<CoachEntity> findByTrainId(String trainId);

    void deleteByTrainId(String trainId);
}
