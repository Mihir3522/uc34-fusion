package com.amnex.uc34.equipment.connector;

import com.amnex.uc34.equipment.settings.RuntimeSettings;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Lists the connectors this system offers and whether each is switched on. */
@RestController
public class ConnectorController {
    private final IntegrationPublisher publisher;
    private final RuntimeSettings settings;
    private final boolean webhook;

    public ConnectorController(IntegrationPublisher publisher, RuntimeSettings settings,
                               @Value("${uc34.notify.webhook-url:}") String webhookUrl) {
        this.publisher = publisher;
        this.settings = settings;
        this.webhook = webhookUrl != null && !webhookUrl.isBlank();
    }

    public record ConnectorView(String name, String direction, String endpoint, boolean enabled, String description) {
    }

    @GetMapping("/api/v1/admin/connectors")
    @PreAuthorize("hasRole('ADMIN')")
    public List<ConnectorView> list() {
        return List.of(
                new ConnectorView("Alert events", "Outbound", "Kafka topic " + publisher.topic(),
                        settings.flag("flag.integrationEvents"),
                        "Alert opened, acknowledged and resolved events (schema uc34.alert-event.v1)"),
                new ConnectorView("Alert webhook", "Outbound", "NOTIFY_WEBHOOK_URL",
                        webhook && settings.flag("flag.notifications"),
                        "Posts each new alert to a chat or SMS-gateway webhook"),
                new ConnectorView("Generic telemetry", "Inbound", "POST /ingest/v1/connectors/generic", true,
                        "One record per timestamp with many signals, as fleet and CAN/GPS gateways send"),
                new ConnectorView("Health and alerts API", "Outbound", "GET /api/v1/assets, /api/v1/alerts", true,
                        "REST read access for other products, with a Keycloak token"));
    }

    @GetMapping("/api/v1/flags")
    @PreAuthorize(com.amnex.uc34.equipment.config.SecurityConfig.ANY_ROLE)
    public Map<String, Boolean> flags() {
        return Map.of("exports", settings.flag("flag.exports"), "notifications", settings.flag("flag.notifications"));
    }
}
