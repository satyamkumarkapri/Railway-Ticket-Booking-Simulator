package com.railway.infrastructure.persistence.jpa;

import com.railway.infrastructure.persistence.entity.TrainBaseFareEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TrainBaseFareJpaRepository
        extends JpaRepository<TrainBaseFareEntity, TrainBaseFareEntity.TrainBaseFareId> {

    List<TrainBaseFareEntity> findByIdTrainId(String trainId);

    void deleteByIdTrainId(String trainId);
}
