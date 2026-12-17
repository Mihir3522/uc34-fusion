package com.amnex.uc34.equipment.stream;

import com.amnex.uc34.equipment.common.Json;
import com.amnex.uc34.equipment.comparison.GroundTruthEvent;
import com.amnex.uc34.equipment.comparison.GroundTruthRepository;
import com.amnex.uc34.equipment.comparison.ThresholdAlarm;
import com.amnex.uc34.equipment.comparison.ThresholdAlarmRepository;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Kafka consumers. Topics are keyed by assetId, so one asset is always handled by one consumer thread. */
@Component
public class StreamListeners {
    private static final Logger LOG = LoggerFactory.getLogger(StreamListeners.class);

    private final WindowProcessor processor;
    private final ThresholdAlarmRepository alarms;
    private final GroundTruthRepository truth;
    private final Json json;

    public StreamListeners(WindowProcessor processor, ThresholdAlarmRepository alarms, GroundTruthRepository truth,
                           Json json) {
        this.processor = processor;
        this.alarms = alarms;
        this.truth = truth;
        this.json = json;
    }

    @KafkaListener(topics = "${uc34.topics.windows}", groupId = "equipment-api-windows", concurrency = "3")
    public void onWindow(String payload) {
        try {
            processor.process(json.read(payload, FusionWindow.class));
        } catch (RuntimeException e) {
            LOG.warn("window not processed: {}", e.getMessage());
        }
    }

    @KafkaListener(topics = "${uc34.topics.baseline}", groupId = "equipment-api-baseline")
    public void onBaseline(String payload) {
        try {
            BaselineAlarm a = json.read(payload, BaselineAlarm.class);
            alarms.save(new ThresholdAlarm(a.assetId(), a.sensor(), Instant.ofEpochMilli(a.ts()), a.value(), a.limit(),
                    a.direction()));
        } catch (RuntimeException e) {
            LOG.warn("baseline alarm not stored: {}", e.getMessage());
        }
    }

    @KafkaListener(topics = "${uc34.topics.labels}", groupId = "equipment-api-labels")
    public void onLabel(String payload) {
        try {
            LabelMessage l = json.read(payload, LabelMessage.class);
            Instant start = Instant.ofEpochMilli(Math.round(l.start() * 1000));
            if (!truth.existsByAssetIdAndStartTs(l.assetId(), start)) {
                truth.save(new GroundTruthEvent(l.assetId(), l.faultType(), start,
                        Instant.ofEpochMilli(Math.round(l.end() * 1000)), l.severity()));
            }
        } catch (RuntimeException e) {
            LOG.warn("label not stored: {}", e.getMessage());
        }
    }
}
