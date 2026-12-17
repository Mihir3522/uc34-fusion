package com.amnex.uc34.equipment.report;

import com.amnex.uc34.equipment.alert.Alert;
import com.amnex.uc34.equipment.alert.AlertRepository;
import com.amnex.uc34.equipment.audit.AuditEntry;
import com.amnex.uc34.equipment.audit.AuditRepository;
import com.amnex.uc34.equipment.audit.AuditService;
import com.amnex.uc34.equipment.comparison.ComparisonCalculator.MethodResult;
import com.amnex.uc34.equipment.comparison.ComparisonService;
import com.amnex.uc34.equipment.config.SecurityConfig;
import com.amnex.uc34.equipment.settings.RuntimeSettings;
import java.security.Principal;
import java.time.Instant;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Reporting & Export: CSV downloads of alerts, the threshold-vs-fusion comparison and the audit trail. */
@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {
    private final AlertRepository alerts;
    private final ComparisonService comparison;
    private final AuditRepository auditRepo;
    private final AuditService audit;
    private final RuntimeSettings settings;

    public ReportController(AlertRepository alerts, ComparisonService comparison, AuditRepository auditRepo,
                            AuditService audit, RuntimeSettings settings) {
        this.settings = settings;
        this.alerts = alerts;
        this.comparison = comparison;
        this.auditRepo = auditRepo;
        this.audit = audit;
    }

    @GetMapping("/alerts.csv")
    @PreAuthorize(SecurityConfig.ANY_ROLE)
    public ResponseEntity<String> alerts(@RequestParam(defaultValue = "24") double hours, Principal who) {
        Instant to = Instant.now();
        Csv csv = new Csv().row("id", "asset", "status", "severity", "mode", "primary_driver", "hypothesis",
                "raised_at", "cleared_at", "grouped_windows", "reopen_count", "lowest_health", "latency_ms",
                "acknowledged_by", "resolved_by", "explanation");
        for (Alert a : alerts.findByTriggerWindowEndBetween(from(to, hours), to)) {
            csv.row(a.getId(), a.getAssetId(), a.getStatus(), a.getSeverity(), a.getMode(), a.getPrimaryDriver(),
                    a.getHypothesis(), a.getCreatedAt(), a.getClearedAt(), a.getOccurrences(), a.getReopenCount(),
                    a.getMinHealth(), a.getLatencyMs(), a.getAcknowledgedBy(), a.getResolvedBy(),
                    a.getExplanation());
        }
        return file("alerts.csv", csv, who, hours);
    }

    @GetMapping("/comparison.csv")
    @PreAuthorize(SecurityConfig.ANY_ROLE)
    public ResponseEntity<String> comparison(@RequestParam(defaultValue = "24") double hours, Principal who) {
        Instant to = Instant.now();
        var s = comparison.summary(from(to, hours), to);
        Csv csv = new Csv().row("method", "alarms", "false_alarms", "faults", "detected", "precision", "recall",
                "f1", "false_alarms_per_asset_per_day", "mean_detection_delay_s");
        method(csv, "threshold_baseline", s.result().threshold());
        method(csv, "multisensor_fusion", s.result().fusion());
        csv.row("false_alarm_reduction_pct", s.result().falseAlarmReductionPct());
        return file("comparison.csv", csv, who, hours);
    }

    @GetMapping("/audit.csv")
    @PreAuthorize("hasAuthority('P_AUDIT_VIEW')")
    public ResponseEntity<String> audit(Principal who) {
        Csv csv = new Csv().row("time", "actor", "action", "entity_type", "entity_id", "details");
        for (AuditEntry e : auditRepo.findAllByOrderByTsDesc(PageRequest.of(0, 5000))) {
            csv.row(e.getTs(), e.getActor(), e.getAction(), e.getEntityType(), e.getEntityId(), e.getDetails());
        }
        return file("audit.csv", csv, who, 0);
    }

    private static void method(Csv csv, String name, MethodResult m) {
        csv.row(name, m.alarms(), m.falseAlarms(), m.faults(), m.detected(), m.precision(), m.recall(), m.f1(),
                m.falseAlarmsPerAssetPerDay(), m.meanDetectionDelayS());
    }

    private static Instant from(Instant to, double hours) {
        double h = Math.min(Math.max(hours, 0.05), 24 * 30);
        return to.minusSeconds((long) (h * 3600));
    }

    private ResponseEntity<String> file(String name, Csv csv, Principal who, double hours) {
        if (!settings.flag("flag.exports")) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.FORBIDDEN, "exports are switched off");
        }
        audit.record(who.getName(), "report.export", "report", name, Map.of("hours", hours));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + name + "\"")
                .contentType(new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8))
                .body(csv.toString());
    }
}
