package com.railway.infrastructure.persistence.jpa;

import com.railway.infrastructure.persistence.entity.TrainRouteEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TrainRouteJpaRepository extends JpaRepository<TrainRouteEntity, Long> {

    List<TrainRouteEntity> findByTrainIdOrderByStopOrderAsc(String trainId);

    void deleteByTrainId(String trainId);
}
