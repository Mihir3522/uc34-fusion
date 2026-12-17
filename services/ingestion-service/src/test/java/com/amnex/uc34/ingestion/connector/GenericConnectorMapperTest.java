package com.amnex.uc34.ingestion.connector;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.amnex.uc34.ingestion.connector.GenericConnectorMapper.ExternalRecord;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class GenericConnectorMapperTest {

    @Test
    void oneRecordBecomesOneReadingPerSignal() {
        var readings = GenericConnectorMapper.toReadings(List.of(
                new ExternalRecord("2026-12-19T10:15:30Z", Map.of("speed", 42.0, "gps_lat", 23.01))));
        assertEquals(2, readings.size());
        assertEquals(1797675330000L, readings.get(0).ts());
    }

    @Test
    void badOrMissingTimestampIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> GenericConnectorMapper.toReadings(
                List.of(new ExternalRecord("19/12/2026 10:15", Map.of("speed", 1.0)))));
        assertThrows(IllegalArgumentException.class, () -> GenericConnectorMapper.toReadings(
                List.of(new ExternalRecord(null, Map.of("speed", 1.0)))));
    }
}
