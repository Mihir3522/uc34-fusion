package com.amnex.uc34.equipment.stream;

import com.amnex.uc34.equipment.alert.Alert;
import com.amnex.uc34.equipment.alert.AlertPolicy;
import com.amnex.uc34.equipment.alert.AlertPolicyState;
import com.amnex.uc34.equipment.alert.AlertPolicyStateRepository;
import com.amnex.uc34.equipment.alert.AlertRepository;
import com.amnex.uc34.equipment.alert.ExplanationBuilder;
import com.amnex.uc34.equipment.asset.AssetState;
import com.amnex.uc34.equipment.asset.AssetStateRepository;
import com.amnex.uc34.equipment.asset.HealthSample;
import com.amnex.uc34.equipment.asset.HealthSampleRepository;
import com.amnex.uc34.equipment.audit.AuditService;
import com.amnex.uc34.equipment.common.Json;
import com.amnex.uc34.equipment.config.AlertProperties;
import com.amnex.uc34.equipment.connector.IntegrationPublisher;
import com.amnex.uc34.equipment.notify.NotificationService;
import com.amnex.uc34.equipment.settings.RuntimeSettings;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Applies one fused window: updates the asset's live state and health history, then runs the
 * alert policy (persistence, grouping, suppression) under a per-asset row lock.
 */
@Service
public class WindowProcessor {
    private final AssetStateRepository states;
    private final HealthSampleRepository samples;
    private final AlertPolicyStateRepository policyStates;
    private final AlertRepository alerts;
    private final AuditService audit;
    private final NotificationService notifications;
    private final IntegrationPublisher integration;
    private final RuntimeSettings settings;
    private final Json json;
    private final AlertProperties props;
    private final MeterRegistry meters;
    private final Timer latency;

    public WindowProcessor(AssetStateRepository states, HealthSampleRepository samples,
                           AlertPolicyStateRepository policyStates, AlertRepository alerts, AuditService audit,
                           NotificationService notifications, IntegrationPublisher integration,
                           RuntimeSettings settings, Json json, AlertProperties props, MeterRegistry meters) {
        this.states = states;
        this.samples = samples;
        this.policyStates = policyStates;
        this.alerts = alerts;
        this.audit = audit;
        this.notifications = notifications;
        this.integration = integration;
        this.settings = settings;
        this.json = json;
        this.props = props;
        this.meters = meters;
        this.latency = Timer.builder("uc34.alert.latency").description("window end -> alert persisted")
                .publishPercentiles(0.5, 0.95).register(meters);
    }

    @Transactional
    public void process(FusionWindow w) {
        Instant t = Instant.ofEpochMilli(w.windowEnd());
        AssetState s = states.findById(w.assetId()).orElseGet(() -> new AssetState(w.assetId()));
        s.apply(w.mode(), w.modeConfidence(), w.healthIndex(), w.scoreRatio(), w.anomalous(),
                json.write(w.contributions()), json.write(w.sensors()), w.modelVersion(), t);
        states.save(s);

        AlertPolicyState ps = policyStates.lockByAssetId(w.assetId())
                .orElseGet(() -> policyStates.save(new AlertPolicyState(w.assetId())));
        if (w.windowEnd() - ps.getLastSampleMs() >= props.healthSampleSeconds() * 1000L) {
            samples.save(new HealthSample(w.assetId(), t, w.healthIndex(), w.scoreRatio(), w.mode(), w.anomalous()));
            ps.setLastSampleMs(w.windowEnd());
        }

        AlertPolicy.Memory m = ps.toMemory();
        // Policy parameters are runtime settings (Configuration module): a change applies to the next window.
        AlertPolicy policy = new AlertPolicy(settings.getInt("alert.k"), settings.getInt("alert.n"),
                settings.getInt("alert.clearWindows"), settings.getInt("alert.cooldownSeconds") * 1000L);
        AlertPolicy.Decision d = policy.step(m, w.windowEnd(), w.anomalous());
        ps.fromMemory(m);
        switch (d) {
            case CREATE -> {
                Instant now = Instant.now();
                Alert a = new Alert(w.assetId(), w.mode(), t, now, w.modelVersion());
                applyExplanation(a, w.contributions(), w);
                a.observe(t, w.scoreRatio(), w.healthIndex());
                a = alerts.save(a);
                ps.setAlertId(a.getId());
                latency.record(Duration.ofMillis(Math.max(0, a.getLatencyMs())));
                meters.counter("uc34.alerts.created").increment();
                audit.record("system", "alert.create", "alert", String.valueOf(a.getId()),
                        Map.of("assetId", w.assetId(), "explanation", a.getExplanation()));
                notifications.alertOpened(a);
                integration.publish("alert.opened", a);
            }
            case REOPEN -> withAlert(ps, a -> {
                a.reopen(t);
                a.observe(t, w.scoreRatio(), w.healthIndex());
                meters.counter("uc34.alerts.reopened").increment();
            });
            case UPDATE -> withAlert(ps, a -> {
                Map<String, Double> merged = ExplanationBuilder.merge(json.doubleMap(a.getDrivers()),
                        a.getOccurrences(), w.contributions());
                applyExplanation(a, merged, w);
                a.incrementOccurrences();
                a.observe(t, w.scoreRatio(), w.healthIndex());
                meters.counter("uc34.alerts.grouped_windows").increment();
            });
            case CLEAR -> withAlert(ps, a -> a.clear(t));
            case NONE -> { }
        }
        policyStates.save(ps);
    }

    private void applyExplanation(Alert a, Map<String, Double> contributions, FusionWindow w) {
        var e = ExplanationBuilder.build(contributions, w.mode(), Math.max(w.scoreRatio(), a.getPeakRatio()));
        a.explain(e, json.write(contributions));
    }

    private void withAlert(AlertPolicyState ps, java.util.function.Consumer<Alert> f) {
        if (ps.getAlertId() != null) {
            alerts.findById(ps.getAlertId()).ifPresent(f);
        }
    }
}
