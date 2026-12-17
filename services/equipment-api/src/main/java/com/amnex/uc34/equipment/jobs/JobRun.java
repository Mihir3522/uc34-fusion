package com.amnex.uc34.equipment.jobs;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "job_run", schema = "equipment")
public class JobRun {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "job_name", nullable = false, length = 64)
    private String jobName;
    @Column(name = "triggered_by", nullable = false, length = 64)
    private String triggeredBy;
    @Column(name = "started_at", nullable = false)
    private Instant startedAt;
    @Column(name = "finished_at")
    private Instant finishedAt;
    @Column(nullable = false, length = 16)
    private String status;
    @Column(columnDefinition = "text")
    private String detail;

    protected JobRun() {
    }

    public JobRun(String jobName, String triggeredBy, Instant startedAt, String status, String detail) {
        this.jobName = jobName;
        this.triggeredBy = triggeredBy;
        this.startedAt = startedAt;
        this.finishedAt = Instant.now();
        this.status = status;
        this.detail = detail;
    }

    public Long getId() { return id; }
    public String getJobName() { return jobName; }
    public String getTriggeredBy() { return triggeredBy; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getFinishedAt() { return finishedAt; }
    public String getStatus() { return status; }
    public String getDetail() { return detail; }
}
