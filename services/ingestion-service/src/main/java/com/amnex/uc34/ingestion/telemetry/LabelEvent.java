package com.amnex.uc34.ingestion.telemetry;

/** Ground-truth fault interval from the simulator. Used only by evaluation / DOM-06, never by scoring. */
public record LabelEvent(String assetId, String faultType, double start, double end, Double severity) {
}
