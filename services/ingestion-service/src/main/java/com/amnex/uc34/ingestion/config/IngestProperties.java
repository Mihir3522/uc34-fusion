package com.amnex.uc34.ingestion.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Ingestion settings. Secrets (bootstrap secret) come from the environment, never from code.
 *
 * @param topicRaw             Kafka topic for raw telemetry
 * @param topicLabels          Kafka topic for ground-truth labels (evaluation only)
 * @param maxBatchReadings     maximum readings in one HTTPS batch
 * @param maxReadingsPerSecond per-device rate limit
 * @param maxClockSkewSeconds  accepted |event time - server time|
 * @param bootstrapSecret      DEVICE_BOOTSTRAP_SECRET used to provision demo devices
 * @param bootstrapAssets      assets to provision at start-up (device id = "dev-" + asset)
 */
@ConfigurationProperties(prefix = "uc34.ingest")
public record IngestProperties(
        String topicRaw,
        String topicLabels,
        int maxBatchReadings,
        int maxReadingsPerSecond,
        long maxClockSkewSeconds,
        String bootstrapSecret,
        List<String> bootstrapAssets) {
}
