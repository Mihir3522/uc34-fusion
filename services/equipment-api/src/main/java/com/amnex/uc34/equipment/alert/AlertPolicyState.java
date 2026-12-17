package com.amnex.uc34.equipment.alert;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Persisted {@link AlertPolicy.Memory} per asset, so the policy survives restarts and scale-out. */
@Entity
@Table(name = "alert_policy_state", schema = "equipment")
public class AlertPolicyState {
    @Id
    @Column(name = "asset_id", length = 32)
    private String assetId;
    private int flags;
    @Column(name = "normal_run")
    private int normalRun;
    private boolean active;
    @Column(name = "cleared_at_ms")
    private Long clearedAtMs;
    @Column(name = "alert_id")
    private Long alertId;
    @Column(name = "last_sample_ms")
    private long lastSampleMs;

    protected AlertPolicyState() {
    }

    public AlertPolicyState(String assetId) {
        this.assetId = assetId;
    }

    public AlertPolicy.Memory toMemory() {
        AlertPolicy.Memory m = new AlertPolicy.Memory();
        m.flags = flags;
        m.normalRun = normalRun;
        m.active = active;
        m.clearedAtMs = clearedAtMs;
        return m;
    }

    public void fromMemory(AlertPolicy.Memory m) {
        flags = m.flags;
        normalRun = m.normalRun;
        active = m.active;
        clearedAtMs = m.clearedAtMs;
    }

    public Long getAlertId() { return alertId; }
    public void setAlertId(Long alertId) { this.alertId = alertId; }
    public long getLastSampleMs() { return lastSampleMs; }
    public void setLastSampleMs(long v) { this.lastSampleMs = v; }
}
