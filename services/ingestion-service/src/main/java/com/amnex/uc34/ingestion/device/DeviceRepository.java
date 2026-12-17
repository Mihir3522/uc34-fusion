package com.amnex.uc34.ingestion.device;

import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface DeviceRepository extends JpaRepository<Device, String> {

    @Modifying
    @Transactional
    @Query("update Device d set d.lastSeenAt = :t where d.deviceId = :id")
    void touch(@Param("id") String deviceId, @Param("t") Instant t);
}
