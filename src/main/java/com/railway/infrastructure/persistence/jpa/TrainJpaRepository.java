package com.railway.infrastructure.persistence.jpa;

import com.railway.infrastructure.persistence.entity.TrainEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TrainJpaRepository extends JpaRepository<TrainEntity, String> {

    Optional<TrainEntity> findByTrainNumber(String trainNumber);

    boolean existsByTrainNumber(String trainNumber);

    @Query("""
            SELECT t FROM TrainEntity t
            WHERE LOWER(t.trainNumber) LIKE LOWER(CONCAT('%', :kw, '%'))
               OR LOWER(t.trainName) LIKE LOWER(CONCAT('%', :kw, '%'))
               OR LOWER(t.sourceStationCode) LIKE LOWER(CONCAT('%', :kw, '%'))
               OR LOWER(t.destinationStationCode) LIKE LOWER(CONCAT('%', :kw, '%'))
            """)
    List<TrainEntity> searchByKeyword(@Param("kw") String keyword);
}
