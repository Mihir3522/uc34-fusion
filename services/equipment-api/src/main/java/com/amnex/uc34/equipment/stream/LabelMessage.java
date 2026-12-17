package com.amnex.uc34.equipment.stream;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Contract of topic telemetry.labels (ground truth; epoch seconds). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record LabelMessage(String assetId, String faultType, double start, double end, Double severity) {
}
