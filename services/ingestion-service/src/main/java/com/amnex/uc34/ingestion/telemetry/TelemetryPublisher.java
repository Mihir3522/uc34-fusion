package com.amnex.uc34.ingestion.telemetry;

import com.amnex.uc34.ingestion.config.IngestProperties;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Publishes validated batches to Kafka keyed by assetId (keeps per-asset ordering). */
@Component
public class TelemetryPublisher {
    private final KafkaTemplate<String, String> kafka;
    private final JsonMapper json;
    private final IngestProperties props;
    private final MeterRegistry meters;

    public TelemetryPublisher(KafkaTemplate<String, String> kafka, JsonMapper json, IngestProperties props,
                              MeterRegistry meters) {
        this.kafka = kafka;
        this.json = json;
        this.props = props;
        this.meters = meters;
    }

    public void publish(String transport, String deviceId, String assetId, List<Reading> readings) {
        if (readings.isEmpty()) {
            return;
        }
        Map<String, Object> msg = new LinkedHashMap<>();
        msg.put("assetId", assetId);
        msg.put("deviceId", deviceId);
        msg.put("receivedAt", System.currentTimeMillis());
        msg.put("readings", readings);
        kafka.send(props.topicRaw(), assetId, json.writeValueAsString(msg));
        Counter.builder("uc34.ingest.readings").tag("transport", transport).register(meters).increment(readings.size());
    }

    public void publishLabel(LabelEvent label) {
        kafka.send(props.topicLabels(), label.assetId(), json.writeValueAsString(label));
    }

    public void rejected(String reason, int n) {
        if (n > 0) {
            Counter.builder("uc34.ingest.rejected").tag("reason", reason).register(meters).increment(n);
        }
    }
}
