package com.amnex.uc34.equipment.alert;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;

/** One alert = one fault episode on one asset (grouped, de-duplicated, explained). */
@Entity
@Table(name = "alert", schema = "equipment")
public class Alert {
    public enum Status { OPEN, ACKNOWLEDGED, RESOLVED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "asset_id", nullable = false, length = 32)
    private String assetId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Status status = Status.OPEN;
    @Column(nullable = false)
    private boolean active = true;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Severity severity;
    @Column(length = 16)
    private String mode;
    @Column(name = "primary_driver", length = 32)
    private String primaryDriver;
    @Column(columnDefinition = "text")
    private String drivers;
    @Column(columnDefinition = "text")
    private String explanation;
    @Column(length = 128)
    private String hypothesis;
    @Column(name = "trigger_window_end", nullable = false)
    private Instant triggerWindowEnd;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "last_seen_at")
    private Instant lastSeenAt;
    @Column(name = "cleared_at")
    private Instant clearedAt;
    private int occurrences;
    @Column(name = "reopen_count")
    private int reopenCount;
    @Column(name = "peak_ratio")
    private double peakRatio;
    @Column(name = "min_health")
    private double minHealth;
    @Column(name = "latency_ms")
    private long latencyMs;
    @Column(name = "model_version", length = 64)
    private String modelVersion;
    @Column(name = "acknowledged_by", length = 64)
    private String acknowledgedBy;
    @Column(name = "acknowledged_at")
    private Instant acknowledgedAt;
    @Column(name = "resolved_by", length = 64)
    private String resolvedBy;
    @Column(name = "resolved_at")
    private Instant resolvedAt;
    @Column(columnDefinition = "text")
    private String note;
    @Version
    private long version;

    protected Alert() {
    }

    public Alert(String assetId, String mode, Instant triggerWindowEnd, Instant createdAt, String modelVersion) {
        this.assetId = assetId;
        this.mode = mode;
        this.triggerWindowEnd = triggerWindowEnd;
        this.createdAt = createdAt;
        this.lastSeenAt = triggerWindowEnd;
        this.latencyMs = createdAt.toEpochMilli() - triggerWindowEnd.toEpochMilli();
        this.modelVersion = modelVersion;
        this.occurrences = 1;
        this.minHealth = 100;
    }

    public void explain(ExplanationBuilder.Explanation e, String driversJson) {
        this.primaryDriver = e.primary();
        this.drivers = driversJson;
        this.explanation = e.text();
        this.hypothesis = e.hypothesis();
    }

    public void observe(Instant t, double ratio, double health) {
        this.lastSeenAt = t;
        this.peakRatio = Math.max(peakRatio, ratio);
        this.minHealth = Math.min(minHealth, health);
        this.severity = Severity.of(minHealth);
    }

    public void incrementOccurrences() { occurrences++; }

    public void reopen(Instant t) {
        active = true;
        clearedAt = null;
        reopenCount++;
        lastSeenAt = t;
        if (status == Status.RESOLVED) {
            status = Status.OPEN;
        }
    }

    public void clear(Instant t) {
        active = false;
        clearedAt = t;
    }

    public void acknowledge(String user, String note) {
        if (status != Status.OPEN) {
            throw new IllegalStateException("only OPEN alerts can be acknowledged");
        }
        status = Status.ACKNOWLEDGED;
        acknowledgedBy = user;
        acknowledgedAt = Instant.now();
        if (note != null && !note.isBlank()) {
            this.note = note;
        }
    }

    public void resolve(String user, String note) {
        if (status == Status.RESOLVED) {
            throw new IllegalStateException("already resolved");
        }
        status = Status.RESOLVED;
        resolvedBy = user;
        resolvedAt = Instant.now();
        if (note != null && !note.isBlank()) {
            this.note = note;
        }
    }

    public Long getId() { return id; }
    public String getAssetId() { return assetId; }
    public Status getStatus() { return status; }
    public boolean isActive() { return active; }
    public Severity getSeverity() { return severity; }
    public String getMode() { return mode; }
    public String getPrimaryDriver() { return primaryDriver; }
    public String getDrivers() { return drivers; }
    public String getExplanation() { return explanation; }
    public String getHypothesis() { return hypothesis; }
    public Instant getTriggerWindowEnd() { return triggerWindowEnd; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getLastSeenAt() { return lastSeenAt; }
    public Instant getClearedAt() { return clearedAt; }
    public int getOccurrences() { return occurrences; }
    public int getReopenCount() { return reopenCount; }
    public double getPeakRatio() { return peakRatio; }
    public double getMinHealth() { return minHealth; }
    public long getLatencyMs() { return latencyMs; }
    public String getModelVersion() { return modelVersion; }
    public String getAcknowledgedBy() { return acknowledgedBy; }
    public Instant getAcknowledgedAt() { return acknowledgedAt; }
    public String getResolvedBy() { return resolvedBy; }
    public Instant getResolvedAt() { return resolvedAt; }
    public String getNote() { return note; }
}
