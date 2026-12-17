package com.amnex.uc34.equipment.jobs;

import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JobRunRepository extends JpaRepository<JobRun, Long> {
    List<JobRun> findAllByOrderByStartedAtDesc(Pageable page);
}
