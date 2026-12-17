package com.amnex.uc34.equipment.asset;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HealthSampleRepository extends JpaRepository<HealthSample, Long> {
    List<HealthSample> findByAssetIdAndTsAfterOrderByTsAsc(String assetId, Instant after);
}
