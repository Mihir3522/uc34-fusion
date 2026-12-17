package com.amnex.uc34.equipment.comparison;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.amnex.uc34.equipment.comparison.ComparisonCalculator.Event;
import com.amnex.uc34.equipment.comparison.ComparisonCalculator.Trigger;
import java.util.List;
import org.junit.jupiter.api.Test;

class ComparisonCalculatorTest {

    @Test
    void computesPrecisionRecallAndFalseAlarmReduction() {
        long day = 86_400_000L;
        List<Event> events = List.of(new Event("A", 1_000_000, 1_600_000), new Event("B", 5_000_000, 5_300_000));
        List<Trigger> threshold = List.of(
                new Trigger("A", 1_500_000),              // TP (late)
                new Trigger("A", 10_000), new Trigger("A", 20_000), new Trigger("B", 30_000),
                new Trigger("B", 9_000_000));             // 4 false alarms, event B missed
        List<Trigger> fusion = List.of(new Trigger("A", 1_090_000), new Trigger("B", 5_100_000),
                new Trigger("B", 7_000_000));             // 1 false alarm
        var r = ComparisonCalculator.compare(events, threshold, fusion, 2, 0, day, 120_000);
        assertEquals(4, r.threshold().falseAlarms());
        assertEquals(0.5, r.threshold().recall());
        assertEquals(1.0, r.fusion().recall());
        assertEquals(0.6667, r.fusion().precision());
        assertEquals(0.8, r.fusion().f1());
        assertEquals(75.0, r.falseAlarmReductionPct());
        assertEquals(95.0, r.fusion().meanDetectionDelayS());
        assertEquals(500.0, r.threshold().meanDetectionDelayS());
    }

    @Test
    void graceWindowCountsTriggerAfterEnd() {
        var r = ComparisonCalculator.compare(List.of(new Event("A", 0, 1000)), List.of(),
                List.of(new Trigger("A", 100_000)), 1, 0, 86_400_000L, 120_000);
        assertEquals(0, r.fusion().falseAlarms());
        assertEquals(null, r.falseAlarmReductionPct());
    }
}
