package com.amnex.uc34.equipment.comparison;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ThresholdAlarmRepository extends JpaRepository<ThresholdAlarm, Long> {
    List<ThresholdAlarm> findByTsBetween(Instant from, Instant to);
}
