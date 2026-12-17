package com.amnex.uc34.equipment.alert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

class ExplanationBuilderTest {

    @Test
    void bearingPatternNamesVibrationAndTemperature() {
        var e = ExplanationBuilder.build(Map.of("vibration", 0.55, "temperature", 0.35, "current", 0.06,
                "pressure", 0.04), "load", 2.4);
        assertEquals("vibration", e.primary());
        assertTrue(e.text().contains("vibration (55%)"));
        assertTrue(e.text().contains("bearing temperature (35%)"));
        assertEquals("bearing wear / lubrication loss", e.hypothesis());
        assertEquals(4, e.drivers().size());
    }

    @Test
    void cavitationPattern() {
        var e = ExplanationBuilder.build(Map.of("pressure", 0.6, "vibration", 0.3, "current", 0.1,
                "temperature", 0.0), "load", 1.7);
        assertTrue(e.hypothesis().startsWith("cavitation"));
    }

    @Test
    void mergeFollowsEvolvingFaultAfterWarmup() {
        Map<String, Double> m = Map.of("vibration", 1.0, "temperature", 0.0);
        for (int n = 1; n < 60; n++) {
            m = ExplanationBuilder.merge(m, n, Map.of("vibration", 0.3, "temperature", 0.7));
        }
        assertTrue(m.get("temperature") > 0.65);
    }

    @Test
    void mergeKeepsRunningAverage() {
        var m = ExplanationBuilder.merge(Map.of("vibration", 1.0, "current", 0.0), 1,
                Map.of("vibration", 0.0, "current", 1.0));
        assertEquals(0.5, m.get("vibration"), 1e-9);
        assertEquals(0.5, m.get("current"), 1e-9);
    }
}
