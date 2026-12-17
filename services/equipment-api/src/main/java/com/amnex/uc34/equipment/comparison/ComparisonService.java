package com.amnex.uc34.equipment.comparison;

import com.amnex.uc34.equipment.alert.Alert;
import com.amnex.uc34.equipment.alert.AlertRepository;
import com.amnex.uc34.equipment.asset.AssetRepository;
import com.amnex.uc34.equipment.config.AlertProperties;
import com.amnex.uc34.equipment.comparison.ComparisonCalculator.Event;
import com.amnex.uc34.equipment.comparison.ComparisonCalculator.Trigger;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** DOM-06: live threshold-vs-fusion comparison over a time range. */
@Service
public class ComparisonService {
    private final ThresholdAlarmRepository alarms;
    private final AlertRepository alerts;
    private final GroundTruthRepository truth;
    private final AssetRepository assets;
    private final AlertProperties props;

    public ComparisonService(ThresholdAlarmRepository alarms, AlertRepository alerts, GroundTruthRepository truth,
                             AssetRepository assets, AlertProperties props) {
        this.alarms = alarms;
        this.alerts = alerts;
        this.truth = truth;
        this.assets = assets;
        this.props = props;
    }

    public record PerAsset(String assetId, int thresholdAlarms, int fusionAlerts, int faults) {
    }

    public record Summary(Instant from, Instant to, ComparisonCalculator.Result result, List<PerAsset> perAsset,
                          Map<String, Long> thresholdBySensor, Double meanAlertLatencyMs, Long maxAlertLatencyMs) {
    }

    @Transactional(readOnly = true)
    public Summary summary(Instant from, Instant to) {
        List<ThresholdAlarm> th = alarms.findByTsBetween(from, to);
        List<Alert> fz = alerts.findByTriggerWindowEndBetween(from, to);
        List<GroundTruthEvent> gt = truth.overlapping(from, to);
        int n = (int) Math.max(1, assets.count());

        List<Event> events = gt.stream()
                .map(e -> new Event(e.getAssetId(), e.getStartTs().toEpochMilli(), e.getEndTs().toEpochMilli())).toList();
        List<Trigger> thT = th.stream().map(a -> new Trigger(a.getAssetId(), a.getTs().toEpochMilli())).toList();
        List<Trigger> fzT = fz.stream()
                .map(a -> new Trigger(a.getAssetId(), a.getTriggerWindowEnd().toEpochMilli())).toList();
        var result = ComparisonCalculator.compare(events, thT, fzT, n, from.toEpochMilli(), to.toEpochMilli(),
                props.graceSeconds() * 1000);

        Map<String, int[]> per = new TreeMap<>();
        th.forEach(a -> per.computeIfAbsent(a.getAssetId(), k -> new int[3])[0]++);
        fz.forEach(a -> per.computeIfAbsent(a.getAssetId(), k -> new int[3])[1]++);
        gt.forEach(e -> per.computeIfAbsent(e.getAssetId(), k -> new int[3])[2]++);
        List<PerAsset> perAsset = new ArrayList<>();
        per.forEach((k, v) -> perAsset.add(new PerAsset(k, v[0], v[1], v[2])));

        Map<String, Long> bySensor = new TreeMap<>();
        th.forEach(a -> bySensor.merge(a.getSensor(), 1L, Long::sum));
        Double meanLat = fz.isEmpty() ? null : fz.stream().mapToLong(Alert::getLatencyMs).average().orElse(0);
        Long maxLat = fz.isEmpty() ? null : fz.stream().mapToLong(Alert::getLatencyMs).max().orElse(0);
        return new Summary(from, to, result, perAsset, bySensor, meanLat, maxLat);
    }
}
