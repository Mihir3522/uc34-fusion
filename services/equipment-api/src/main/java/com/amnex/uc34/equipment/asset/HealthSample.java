package com.amnex.uc34.equipment.asset;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "health_sample", schema = "equipment")
public class HealthSample {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "asset_id", nullable = false, length = 32)
    private String assetId;
    @Column(nullable = false)
    private Instant ts;
    @Column(name = "health_index")
    private double healthIndex;
    @Column(name = "score_ratio")
    private double scoreRatio;
    @Column(length = 16)
    private String mode;
    private boolean anomalous;

    protected HealthSample() {
    }

    public HealthSample(String assetId, Instant ts, double healthIndex, double scoreRatio, String mode,
                        boolean anomalous) {
        this.assetId = assetId;
        this.ts = ts;
        this.healthIndex = healthIndex;
        this.scoreRatio = scoreRatio;
        this.mode = mode;
        this.anomalous = anomalous;
    }

    public Instant getTs() { return ts; }
    public double getHealthIndex() { return healthIndex; }
    public double getScoreRatio() { return scoreRatio; }
    public String getMode() { return mode; }
    public boolean isAnomalous() { return anomalous; }
}
