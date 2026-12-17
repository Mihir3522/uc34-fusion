package com.amnex.uc34.ingestion.telemetry;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Framework-free validation of a batch. Invalid readings are dropped and counted, never forwarded. */
public final class TelemetryValidator {
    public static final Set<String> SENSORS =
            Set.of("vibration", "current", "pressure", "temperature", "speed", "gps_lat", "gps_lon");

    public record Result(List<Reading> accepted, int rejected, String error) {
        public boolean fatal() {
            return error != null;
        }
    }

    private final int maxBatch;
    private final long maxSkewMs;

    public TelemetryValidator(int maxBatch, long maxSkewSeconds) {
        this.maxBatch = maxBatch;
        this.maxSkewMs = maxSkewSeconds * 1000;
    }

    public Result validate(TelemetryBatch batch, String boundAssetId, long nowMs) {
        if (batch == null || batch.readings() == null) {
            return new Result(List.of(), 0, "empty batch");
        }
        if (!boundAssetId.equals(batch.assetId())) {
            return new Result(List.of(), batch.readings().size(), "device is not bound to asset " + batch.assetId());
        }
        if (batch.readings().size() > maxBatch) {
            return new Result(List.of(), batch.readings().size(), "batch larger than " + maxBatch);
        }
        List<Reading> ok = new ArrayList<>(batch.readings().size());
        int bad = 0;
        for (Reading r : batch.readings()) {
            if (r == null || r.sensor() == null || !SENSORS.contains(r.sensor())
                    || !Double.isFinite(r.value()) || Math.abs(r.ts() - nowMs) > maxSkewMs) {
                bad++;
            } else {
                ok.add(r);
            }
        }
        return new Result(ok, bad, null);
    }
}
