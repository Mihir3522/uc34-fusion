package com.amnex.uc34.equipment.asset;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Latest fused state per asset (mode, health index, score, drivers, latest sensor values). */
@Entity
@Table(name = "asset_state", schema = "equipment")
public class AssetState {
    @Id
    @Column(name = "asset_id", length = 32)
    private String assetId;
    @Column(length = 16)
    private String mode;
    @Column(name = "mode_confidence")
    private double modeConfidence;
    @Column(name = "health_index")
    private double healthIndex;
    @Column(name = "score_ratio")
    private double scoreRatio;
    private boolean anomalous;
    @Column(columnDefinition = "text")
    private String contributions;
    @Column(columnDefinition = "text")
    private String sensors;
    @Column(name = "model_version", length = 64)
    private String modelVersion;
    @Column(name = "window_end")
    private Instant windowEnd;
    @Column(name = "updated_at")
    private Instant updatedAt;

    protected AssetState() {
    }

    public AssetState(String assetId) {
        this.assetId = assetId;
    }

    public void apply(String mode, double modeConfidence, double healthIndex, double scoreRatio, boolean anomalous,
                      String contributions, String sensors, String modelVersion, Instant windowEnd) {
        this.mode = mode;
        this.modeConfidence = modeConfidence;
        this.healthIndex = healthIndex;
        this.scoreRatio = scoreRatio;
        this.anomalous = anomalous;
        this.contributions = contributions;
        this.sensors = sensors;
        this.modelVersion = modelVersion;
        this.windowEnd = windowEnd;
        this.updatedAt = Instant.now();
    }

    public String getAssetId() { return assetId; }
    public String getMode() { return mode; }
    public double getModeConfidence() { return modeConfidence; }
    public double getHealthIndex() { return healthIndex; }
    public double getScoreRatio() { return scoreRatio; }
    public boolean isAnomalous() { return anomalous; }
    public String getContributions() { return contributions; }
    public String getSensors() { return sensors; }
    public String getModelVersion() { return modelVersion; }
    public Instant getWindowEnd() { return windowEnd; }
    public Instant getUpdatedAt() { return updatedAt; }
}
