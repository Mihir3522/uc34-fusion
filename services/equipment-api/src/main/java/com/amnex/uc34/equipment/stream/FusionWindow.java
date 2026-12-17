package com.amnex.uc34.equipment.stream;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.Map;

/** Contract of topic fusion.windows (produced by fusion-engine, one record per asset per second). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record FusionWindow(String assetId, long windowEnd, String mode, double modeConfidence, boolean modeStable,
                           double scoreRatio, boolean anomalous, double healthIndex,
                           Map<String, Double> contributions, Map<String, Double> sensors, String modelVersion,
                           long processedAt) {
}
