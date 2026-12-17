package com.amnex.uc34.ingestion.telemetry;

import java.util.List;

/** HTTPS / MQTT payload: all readings of one asset since the previous batch (any mix of sensors and rates). */
public record TelemetryBatch(String assetId, List<Reading> readings) {
}
