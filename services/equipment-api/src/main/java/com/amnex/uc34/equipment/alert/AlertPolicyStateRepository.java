package com.amnex.uc34.equipment.alert;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AlertPolicyStateRepository extends JpaRepository<AlertPolicyState, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from AlertPolicyState s where s.assetId = :assetId")
    Optional<AlertPolicyState> lockByAssetId(@Param("assetId") String assetId);
}
