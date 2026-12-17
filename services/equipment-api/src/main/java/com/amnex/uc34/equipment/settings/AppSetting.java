package com.amnex.uc34.equipment.settings;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "app_setting", schema = "equipment")
public class AppSetting {
    @Id
    @Column(name = "setting_key", length = 64)
    private String key;
    @Column(name = "setting_value", nullable = false, length = 256)
    private String value;
    @Column(name = "updated_by", length = 64)
    private String updatedBy;
    @Column(name = "updated_at")
    private Instant updatedAt;

    protected AppSetting() {
    }

    public AppSetting(String key, String value, String updatedBy) {
        this.key = key;
        set(value, updatedBy);
    }

    public void set(String value, String updatedBy) {
        this.value = value;
        this.updatedBy = updatedBy;
        this.updatedAt = Instant.now();
    }

    public String getKey() { return key; }
    public String getValue() { return value; }
    public String getUpdatedBy() { return updatedBy; }
    public Instant getUpdatedAt() { return updatedAt; }
}
