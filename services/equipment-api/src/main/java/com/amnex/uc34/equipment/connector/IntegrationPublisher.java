package com.amnex.uc34.equipment.connector;

import com.amnex.uc34.equipment.alert.Alert;
import com.amnex.uc34.equipment.common.Json;
import com.amnex.uc34.equipment.settings.RuntimeSettings;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * Product & External Connectors (outbound). Every alert lifecycle event is published to a Kafka topic with
 * a stable, versioned contract so other products (for example Samarth or Trackous) can subscribe after
 * selection without calling this system. Controlled by the feature flag {@code flag.integrationEvents}.
 */
@Component
public class IntegrationPublisher {
    private static final Logger LOG = LoggerFactory.getLogger(IntegrationPublisher.class);

    private final KafkaTemplate<String, String> kafka;
    private final Json json;
    private final RuntimeSettings settings;
    private final String topic;

    public IntegrationPublisher(KafkaTemplate<String, String> kafka, Json json, RuntimeSettings settings,
                                @Value("${uc34.topics.integration:integration.alert-events}") String topic) {
        this.kafka = kafka;
        this.json = json;
        this.settings = settings;
        this.topic = topic;
    }

    public String topic() {
        return topic;
    }

    /** @param event one of alert.opened, alert.acknowledged, alert.resolved */
    public void publish(String event, Alert a) {
        if (!settings.flag("flag.integrationEvents")) {
            return;
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("schema", "uc34.alert-event.v1");
        m.put("event", event);
        m.put("occurredAt", Instant.now().toString());
        m.put("alertId", a.getId());
        m.put("assetId", a.getAssetId());
        m.put("status", String.valueOf(a.getStatus()));
        m.put("severity", String.valueOf(a.getSeverity()));
        m.put("mode", a.getMode());
        m.put("primaryDriver", a.getPrimaryDriver());
        m.put("hypothesis", a.getHypothesis());
        m.put("explanation", a.getExplanation());
        m.put("lowestHealth", a.getMinHealth());
        try {
            kafka.send(topic, a.getAssetId(), json.write(m));
        } catch (RuntimeException e) {
            LOG.warn("integration event not published: {}", e.getMessage());
        }
    }
}
