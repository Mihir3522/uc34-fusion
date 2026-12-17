package com.amnex.uc34.equipment.comparison;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "threshold_alarm", schema = "equipment")
public class ThresholdAlarm {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "asset_id", nullable = false, length = 32)
    private String assetId;
    @Column(nullable = false, length = 32)
    private String sensor;
    @Column(nullable = false)
    private Instant ts;
    private double value;
    @Column(name = "limit_value")
    private double limitValue;
    @Column(length = 8)
    private String direction;

    protected ThresholdAlarm() {
    }

    public ThresholdAlarm(String assetId, String sensor, Instant ts, double value, double limitValue, String direction) {
        this.assetId = assetId;
        this.sensor = sensor;
        this.ts = ts;
        this.value = value;
        this.limitValue = limitValue;
        this.direction = direction;
    }

    public String getAssetId() { return assetId; }
    public String getSensor() { return sensor; }
    public Instant getTs() { return ts; }
    public double getValue() { return value; }
    public double getLimitValue() { return limitValue; }
}
