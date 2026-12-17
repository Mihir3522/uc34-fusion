package com.amnex.uc34.equipment.comparison;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Injected fault interval (evaluation only; never visible to scoring). */
@Entity
@Table(name = "ground_truth_event", schema = "equipment")
public class GroundTruthEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "asset_id", nullable = false, length = 32)
    private String assetId;
    @Column(name = "fault_type", nullable = false, length = 32)
    private String faultType;
    @Column(name = "start_ts", nullable = false)
    private Instant startTs;
    @Column(name = "end_ts", nullable = false)
    private Instant endTs;
    private Double severity;

    protected GroundTruthEvent() {
    }

    public GroundTruthEvent(String assetId, String faultType, Instant startTs, Instant endTs, Double severity) {
        this.assetId = assetId;
        this.faultType = faultType;
        this.startTs = startTs;
        this.endTs = endTs;
        this.severity = severity;
    }

    public String getAssetId() { return assetId; }
    public String getFaultType() { return faultType; }
    public Instant getStartTs() { return startTs; }
    public Instant getEndTs() { return endTs; }
    public Double getSeverity() { return severity; }
}
