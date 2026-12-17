package com.amnex.uc34.equipment.comparison;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GroundTruthRepository extends JpaRepository<GroundTruthEvent, Long> {
    boolean existsByAssetIdAndStartTs(String assetId, Instant startTs);

    @Query("select e from GroundTruthEvent e where e.endTs >= :from and e.startTs <= :to")
    List<GroundTruthEvent> overlapping(@Param("from") Instant from, @Param("to") Instant to);
}
