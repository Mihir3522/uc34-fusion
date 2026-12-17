package com.amnex.uc34.equipment.stream;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Contract of topic baseline.alarms (threshold baseline rising edges). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record BaselineAlarm(String assetId, String sensor, long ts, double value, double limit, String direction) {
}
