package com.amnex.uc34.equipment.alert;

import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AlertRepository extends JpaRepository<Alert, Long> {

    @Query("select a from Alert a where (:status is null or a.status = :status) "
            + "and (:assetId is null or a.assetId = :assetId) order by a.createdAt desc")
    List<Alert> search(@Param("status") Alert.Status status, @Param("assetId") String assetId, Pageable page);

    @Query("select a.assetId, count(a) from Alert a where a.status <> :excluded group by a.assetId")
    List<Object[]> countByAssetExcluding(@Param("excluded") Alert.Status excluded);

    /** Unresolved (OPEN or ACKNOWLEDGED) alerts per asset. */
    default List<Object[]> countActiveByAsset() {
        return countByAssetExcluding(Alert.Status.RESOLVED);
    }

    List<Alert> findByTriggerWindowEndBetween(Instant from, Instant to);

    @Query("select avg(a.latencyMs), max(a.latencyMs), count(a) from Alert a where a.createdAt >= :from")
    List<Object[]> latencyStats(@Param("from") Instant from);
}
