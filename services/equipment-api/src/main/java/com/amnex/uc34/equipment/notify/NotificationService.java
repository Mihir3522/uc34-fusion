package com.amnex.uc34.equipment.notify;

import com.amnex.uc34.equipment.alert.Alert;
import com.amnex.uc34.equipment.common.Json;
import com.amnex.uc34.equipment.settings.RuntimeSettings;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Notification Service. Every opened alert is stored as an in-app notification. When
 * NOTIFY_WEBHOOK_URL is set (for example a Teams, Slack or SMS-gateway webhook), the same message is
 * posted there asynchronously; a webhook failure never blocks or fails alert processing.
 */
@Service
public class NotificationService {
    private static final Logger LOG = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository repo;
    private final Json json;
    private final RuntimeSettings settings;
    private final String webhookUrl;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();

    public NotificationService(NotificationRepository repo, Json json, RuntimeSettings settings,
                               @Value("${uc34.notify.webhook-url:}") String webhookUrl) {
        this.repo = repo;
        this.json = json;
        this.settings = settings;
        this.webhookUrl = webhookUrl == null ? "" : webhookUrl.trim();
    }

    public void alertOpened(Alert a) {
        if (!settings.flag("flag.notifications")) {
            return;
        }
        String message = a.getSeverity() + " alert on " + a.getAssetId() + ": " + a.getExplanation();
        boolean send = !webhookUrl.isEmpty();
        repo.save(new Notification(a.getAssetId(), a.getId(), String.valueOf(a.getSeverity()), message,
                send ? "SENT" : "NOT_CONFIGURED"));
        if (!send) {
            return;
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("text", message);
        body.put("assetId", a.getAssetId());
        body.put("alertId", a.getId());
        body.put("severity", String.valueOf(a.getSeverity()));
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(webhookUrl)).timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.write(body))).build();
            http.sendAsync(req, HttpResponse.BodyHandlers.discarding()).whenComplete((r, e) -> {
                if (e != null || r.statusCode() >= 300) {
                    LOG.warn("alert webhook failed for alert {}", a.getId());
                }
            });
        } catch (RuntimeException e) {
            LOG.warn("alert webhook not sent: {}", e.getMessage());
        }
    }
}
