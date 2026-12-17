package com.amnex.uc34.equipment.notify;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Notification Service: one in-app notification per opened alert (optionally also sent to a webhook). */
@Entity
@Table(name = "notification", schema = "equipment")
public class Notification {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Instant ts = Instant.now();
    @Column(name = "asset_id", nullable = false, length = 32)
    private String assetId;
    @Column(name = "alert_id")
    private Long alertId;
    @Column(length = 16)
    private String severity;
    @Column(columnDefinition = "text")
    private String message;
    @Column(name = "webhook_status", length = 16)
    private String webhookStatus;

    protected Notification() {
    }

    public Notification(String assetId, Long alertId, String severity, String message, String webhookStatus) {
        this.assetId = assetId;
        this.alertId = alertId;
        this.severity = severity;
        this.message = message;
        this.webhookStatus = webhookStatus;
    }

    public Long getId() { return id; }
    public Instant getTs() { return ts; }
    public String getAssetId() { return assetId; }
    public Long getAlertId() { return alertId; }
    public String getSeverity() { return severity; }
    public String getMessage() { return message; }
    public String getWebhookStatus() { return webhookStatus; }
}
