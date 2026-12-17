package com.amnex.uc34.ingestion.telemetry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class TelemetryValidatorTest {
    private final TelemetryValidator v = new TelemetryValidator(5, 600);
    private final long now = 1_766_000_000_000L;

    @Test
    void acceptsMultiRateMixAndDropsBadReadings() {
        TelemetryBatch b = new TelemetryBatch("PMP-01", List.of(
                new Reading("vibration", now, 2.1),
                new Reading("temperature", now - 1000, 51.2),
                new Reading("unknown", now, 1),
                new Reading("current", now, Double.NaN),
                new Reading("pressure", now - 3_600_000, 6.0)));
        TelemetryValidator.Result r = v.validate(b, "PMP-01", now);
        assertFalse(r.fatal());
        assertEquals(2, r.accepted().size());
        assertEquals(3, r.rejected());
    }

    @Test
    void rejectsBatchForAnotherAsset() {
        TelemetryValidator.Result r = v.validate(new TelemetryBatch("PMP-02", List.of(new Reading("vibration", now, 1))),
                "PMP-01", now);
        assertTrue(r.fatal());
    }

    @Test
    void rejectsOversizedBatch() {
        List<Reading> many = java.util.stream.IntStream.range(0, 6).mapToObj(i -> new Reading("vibration", now, i)).toList();
        assertTrue(v.validate(new TelemetryBatch("PMP-01", many), "PMP-01", now).fatal());
    }
}
