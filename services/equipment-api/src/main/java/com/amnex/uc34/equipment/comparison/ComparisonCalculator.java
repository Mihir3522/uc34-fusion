package com.amnex.uc34.equipment.comparison;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * DOM-06: threshold baseline vs fusion on the same period and ground truth (framework-free;
 * same definitions as fusion-engine/app/core/pipeline.evaluate).
 *
 * <p>An alarm/alert is a true positive when its trigger time lies in [start, end + grace] of a labelled
 * fault on the same asset; otherwise it is a false alarm. A fault is detected when any trigger falls in
 * that interval. Precision = TP / all; recall = detected / faults.
 */
public final class ComparisonCalculator {

    public record Event(String assetId, long startMs, long endMs) {
    }

    public record Trigger(String assetId, long tMs) {
    }

    public record MethodResult(int alarms, int falseAlarms, int faults, int detected, double precision, double recall,
                               double f1, double falseAlarmsPerAssetPerDay, Double meanDetectionDelayS) {
    }

    public record Result(MethodResult threshold, MethodResult fusion, Double falseAlarmReductionPct,
                         int assets, double days) {
    }

    private ComparisonCalculator() {
    }

    public static Result compare(List<Event> events, List<Trigger> thresholdAlarms, List<Trigger> fusionAlerts,
                                 int assets, long fromMs, long toMs, long graceMs) {
        double days = Math.max((toMs - fromMs) / 86_400_000.0, 1e-9);
        MethodResult th = method(events, thresholdAlarms, assets, days, graceMs);
        MethodResult fz = method(events, fusionAlerts, assets, days, graceMs);
        Double red = th.falseAlarmsPerAssetPerDay() > 0
                ? round(100 * (1 - fz.falseAlarmsPerAssetPerDay() / th.falseAlarmsPerAssetPerDay()), 1) : null;
        return new Result(th, fz, red, assets, round(days, 4));
    }

    static MethodResult method(List<Event> events, List<Trigger> triggers, int assets, double days, long graceMs) {
        Map<String, List<Event>> byAsset = new HashMap<>();
        events.forEach(e -> byAsset.computeIfAbsent(e.assetId(), a -> new ArrayList<>()).add(e));
        Map<String, List<Long>> trig = new HashMap<>();
        triggers.forEach(t -> trig.computeIfAbsent(t.assetId(), a -> new ArrayList<>()).add(t.tMs()));

        int tp = 0;
        for (Trigger t : triggers) {
            for (Event e : byAsset.getOrDefault(t.assetId(), List.of())) {
                if (t.tMs() >= e.startMs() && t.tMs() <= e.endMs() + graceMs) {
                    tp++;
                    break;
                }
            }
        }
        int detected = 0;
        double delaySum = 0;
        for (Event e : events) {
            long first = Long.MAX_VALUE;
            for (long t : trig.getOrDefault(e.assetId(), List.of())) {
                if (t >= e.startMs() && t <= e.endMs() + graceMs && t < first) {
                    first = t;
                }
            }
            if (first != Long.MAX_VALUE) {
                detected++;
                delaySum += (first - e.startMs()) / 1000.0;
            }
        }
        int n = triggers.size();
        int fp = n - tp;
        double p = n == 0 ? 0 : (double) tp / n;
        double r = events.isEmpty() ? 0 : (double) detected / events.size();
        double f1 = p + r == 0 ? 0 : 2 * p * r / (p + r);
        double fpd = assets == 0 ? 0 : fp / (assets * days);
        return new MethodResult(n, fp, events.size(), detected, round(p, 4), round(r, 4), round(f1, 4), round(fpd, 3),
                detected == 0 ? null : round(delaySum / detected, 1));
    }

    static double round(double v, int digits) {
        double s = Math.pow(10, digits);
        return Math.round(v * s) / s;
    }
}
