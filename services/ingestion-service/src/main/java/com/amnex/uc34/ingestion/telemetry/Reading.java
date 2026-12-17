package com.amnex.uc34.ingestion.telemetry;

/** One sensor sample: sensor name, event time (epoch ms) and value. */
public record Reading(String sensor, long ts, double value) {
}
