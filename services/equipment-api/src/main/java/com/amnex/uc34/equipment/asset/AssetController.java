package com.amnex.uc34.equipment.asset;

import com.amnex.uc34.equipment.alert.AlertRepository;
import com.amnex.uc34.equipment.common.Json;
import com.amnex.uc34.equipment.config.SecurityConfig;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/assets")
@PreAuthorize(SecurityConfig.ANY_ROLE)
public class AssetController {
    private final AssetRepository assets;
    private final AssetStateRepository states;
    private final HealthSampleRepository samples;
    private final AlertRepository alerts;
    private final Json json;

    public AssetController(AssetRepository assets, AssetStateRepository states, HealthSampleRepository samples,
                           AlertRepository alerts, Json json) {
        this.assets = assets;
        this.states = states;
        this.samples = samples;
        this.alerts = alerts;
        this.json = json;
    }

    public record AssetView(String assetId, String name, String assetType, String site, String mode,
                            Double modeConfidence, Double healthIndex, Double scoreRatio, Boolean anomalous,
                            Map<String, Double> contributions, Map<String, Double> sensors, String modelVersion,
                            Instant windowEnd, long activeAlerts, String status) {
    }

    public record HealthPoint(Instant ts, double healthIndex, double scoreRatio, String mode, boolean anomalous) {
    }

    @GetMapping
    public List<AssetView> list() {
        Map<String, AssetState> st = states.findAll().stream()
                .collect(Collectors.toMap(AssetState::getAssetId, Function.identity()));
        Map<String, Long> active = alerts.countActiveByAsset().stream()
                .collect(Collectors.toMap(r -> (String) r[0], r -> (Long) r[1]));
        return assets.findAll().stream()
                .sorted((a, b) -> a.getAssetId().compareTo(b.getAssetId()))
                .map(a -> view(a, st.get(a.getAssetId()), active.getOrDefault(a.getAssetId(), 0L)))
                .toList();
    }

    @GetMapping("/{assetId}")
    public AssetView get(@PathVariable String assetId) {
        Asset a = assets.findById(assetId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        long active = alerts.countActiveByAsset().stream().filter(r -> assetId.equals(r[0]))
                .mapToLong(r -> (Long) r[1]).sum();
        return view(a, states.findById(assetId).orElse(null), active);
    }

    @GetMapping("/{assetId}/health")
    public List<HealthPoint> health(@PathVariable String assetId,
                                    @RequestParam(defaultValue = "30") int minutes) {
        int m = Math.min(Math.max(minutes, 1), 1440);
        return samples.findByAssetIdAndTsAfterOrderByTsAsc(assetId, Instant.now().minusSeconds(m * 60L)).stream()
                .map(s -> new HealthPoint(s.getTs(), s.getHealthIndex(), s.getScoreRatio(), s.getMode(),
                        s.isAnomalous()))
                .toList();
    }

    private AssetView view(Asset a, AssetState s, long activeAlerts) {
        if (s == null) {
            return new AssetView(a.getAssetId(), a.getName(), a.getAssetType(), a.getSite(), null, null, null, null,
                    null, Map.of(), Map.of(), null, null, activeAlerts, "NO_DATA");
        }
        boolean stale = s.getUpdatedAt() == null || s.getUpdatedAt().isBefore(Instant.now().minusSeconds(30));
        String status = stale ? "STALE" : s.getHealthIndex() >= 80 ? "GOOD" : s.getHealthIndex() >= 50 ? "WATCH" : "CRITICAL";
        return new AssetView(a.getAssetId(), a.getName(), a.getAssetType(), a.getSite(), s.getMode(),
                s.getModeConfidence(), s.getHealthIndex(), s.getScoreRatio(), s.isAnomalous(),
                json.doubleMap(s.getContributions()), json.doubleMap(s.getSensors()), s.getModelVersion(),
                s.getWindowEnd(), activeAlerts, status);
    }
}
