package com.amnex.uc34.ingestion.mqtt;

import com.amnex.uc34.ingestion.config.IngestProperties;
import com.amnex.uc34.ingestion.telemetry.TelemetryBatch;
import com.amnex.uc34.ingestion.telemetry.TelemetryPublisher;
import com.amnex.uc34.ingestion.telemetry.TelemetryValidator;
import jakarta.annotation.PreDestroy;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * MQTT transport. Devices authenticate to the broker (Mosquitto password file + ACL restricting each
 * device to {@code devices/<deviceId>/telemetry}); this service subscribes with its own account and
 * checks that the topic's device is bound to the payload's asset (device registry in Valkey/PostgreSQL).
 */
@Component
@ConditionalOnProperty(prefix = "uc34.mqtt", name = "enabled", havingValue = "true")
public class MqttIngestor {
    private static final Logger LOG = LoggerFactory.getLogger(MqttIngestor.class);

    private final TelemetryPublisher publisher;
    private final JsonMapper json;
    private final TelemetryValidator validator;
    private final com.amnex.uc34.ingestion.device.DeviceRepository devices;
    private final String brokerUrl;
    private final String username;
    private final String password;
    private MqttClient client;

    public MqttIngestor(TelemetryPublisher publisher, JsonMapper json, IngestProperties props,
                        com.amnex.uc34.ingestion.device.DeviceRepository devices,
                        @Value("${uc34.mqtt.broker-url}") String brokerUrl,
                        @Value("${uc34.mqtt.username}") String username,
                        @Value("${uc34.mqtt.password}") String password) {
        this.publisher = publisher;
        this.json = json;
        this.devices = devices;
        this.validator = new TelemetryValidator(props.maxBatchReadings(), props.maxClockSkewSeconds());
        this.brokerUrl = brokerUrl;
        this.username = username;
        this.password = password;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void start() throws MqttException {
        client = new MqttClient(brokerUrl, "ingestion-" + ProcessHandle.current().pid(), new MemoryPersistence());
        MqttConnectOptions o = new MqttConnectOptions();
        o.setUserName(username);
        o.setPassword(password.toCharArray());
        o.setAutomaticReconnect(true);
        o.setCleanSession(false);
        client.connect(o);
        client.subscribe("devices/+/telemetry", 1, (topic, msg) -> handle(topic, msg.getPayload()));
        LOG.info("MQTT ingestion subscribed at {}", brokerUrl);
    }

    void handle(String topic, byte[] payload) {
        try {
            String deviceId = topic.split("/")[1];
            String asset = devices.findById(deviceId).filter(d -> d.isEnabled()).map(d -> d.getAssetId()).orElse(null);
            if (asset == null) {
                publisher.rejected("unknown_device", 1);
                return;
            }
            TelemetryBatch batch = json.readValue(payload, TelemetryBatch.class);
            TelemetryValidator.Result r = validator.validate(batch, asset, System.currentTimeMillis());
            if (r.fatal()) {
                publisher.rejected("invalid_batch", r.rejected());
                return;
            }
            publisher.rejected("invalid_reading", r.rejected());
            publisher.publish("mqtt", deviceId, asset, r.accepted());
        } catch (RuntimeException e) {
            publisher.rejected("malformed", 1);
        }
    }

    @PreDestroy
    public void stop() throws MqttException {
        if (client != null && client.isConnected()) {
            client.disconnect();
        }
    }
}
