package com.amnex.uc34.ingestion.connector;

import com.amnex.uc34.ingestion.telemetry.Reading;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Product & External Connectors (inbound): maps the vendor-neutral "one record per timestamp, many signals"
 * shape that fleet and CAN/GPS gateways send into this system's readings (framework-free).
 */
public final class GenericConnectorMapper {

    /** One external record: an ISO-8601 timestamp and a map of signal name to value. */
    public record ExternalRecord(String timestamp, Map<String, Double> signals) {
    }

    /** The request body: the asset and its records. */
    public record ExternalBatch(String assetId, List<ExternalRecord> records) {
    }

    private GenericConnectorMapper() {
    }

    /** @throws IllegalArgumentException when a timestamp is missing or not ISO-8601 */
    public static List<Reading> toReadings(List<ExternalRecord> records) {
        List<Reading> out = new ArrayList<>();
        if (records == null) {
            return out;
        }
        for (ExternalRecord r : records) {
            if (r == null || r.timestamp() == null) {
                throw new IllegalArgumentException("every record needs a timestamp");
            }
            long ts;
            try {
                ts = Instant.parse(r.timestamp()).toEpochMilli();
            } catch (DateTimeParseException e) {
                throw new IllegalArgumentException("timestamp must be ISO-8601, for example 2026-12-19T10:15:30Z");
            }
            if (r.signals() != null) {
                r.signals().forEach((name, value) -> {
                    if (name != null && value != null) {
                        out.add(new Reading(name, ts, value));
                    }
                });
            }
        }
        return out;
    }
}
