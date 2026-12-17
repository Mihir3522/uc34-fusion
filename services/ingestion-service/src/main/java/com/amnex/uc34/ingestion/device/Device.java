package com.amnex.uc34.ingestion.device;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "device", schema = "ingestion")
public class Device {
    @Id
    @Column(name = "device_id", length = 64)
    private String deviceId;

    @Column(name = "asset_id", nullable = false, length = 32)
    private String assetId;

    @Column(name = "key_hash", nullable = false, length = 64)
    private String keyHash;

    @Column(nullable = false)
    private boolean enabled = true;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "last_seen_at")
    private Instant lastSeenAt;

    protected Device() {
    }

    public Device(String deviceId, String assetId, String keyHash) {
        this.deviceId = deviceId;
        this.assetId = assetId;
        this.keyHash = keyHash;
    }

    public String getDeviceId() { return deviceId; }
    public String getAssetId() { return assetId; }
    public String getKeyHash() { return keyHash; }
    public boolean isEnabled() { return enabled; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getLastSeenAt() { return lastSeenAt; }
    public void setKeyHash(String keyHash) { this.keyHash = keyHash; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public void setLastSeenAt(Instant t) { this.lastSeenAt = t; }
}
