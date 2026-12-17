package com.amnex.uc34.equipment.report;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The reports offered on the Reports page (framework-free). Each report is one read-only query over the
 * reporting views and tables; filters are bound as parameters, never concatenated into the SQL.
 */
public final class ReportCatalogue {

    /**
     * @param filters    which filters the page shows: period, asset, severity, status
     * @param params     the bound parameters in order: from, to, asset, severity, status
     * @param permission permission needed beyond a built-in role, or null
     */
    public record ReportDef(String id, String title, String description, List<String> columns,
                            List<String> filters, String permission, String sql, List<String> params) {
    }

    public static final Map<String, ReportDef> REPORTS = reports();

    private static final String ASSET = "(CAST(? AS varchar) IS NULL OR asset_id = CAST(? AS varchar))";

    private ReportCatalogue() {
    }

    private static Map<String, ReportDef> reports() {
        Map<String, ReportDef> m = new LinkedHashMap<>();
        add(m, new ReportDef("fleet-status", "Fleet health status",
                "Current health index, operating mode and open alerts for every asset.",
                List.of("asset_id", "name", "asset_type", "site", "mode", "health_index", "status",
                        "unresolved_alerts", "model_version", "updated_at"),
                List.of("asset"), null,
                "SELECT asset_id, name, asset_type, site, mode, round(health_index::numeric, 1) AS health_index,"
                        + " status, unresolved_alerts, model_version, updated_at"
                        + " FROM equipment.v_fleet_status WHERE " + ASSET
                        + " ORDER BY health_index NULLS LAST, asset_id",
                List.of("asset", "asset")));
        add(m, new ReportDef("alert-register", "Alert register",
                "Every explained alert raised in the period, with its drivers, latency and who handled it.",
                List.of("id", "asset_id", "status", "severity", "mode", "primary_driver", "hypothesis", "raised_at",
                        "cleared_at", "grouped_windows", "reopen_count", "lowest_health", "latency_ms",
                        "acknowledged_by", "acknowledged_at", "resolved_by", "resolved_at", "explanation"),
                List.of("period", "asset", "severity", "status"), null,
                "SELECT id, asset_id, status, severity, mode, primary_driver, hypothesis, created_at AS raised_at,"
                        + " cleared_at, occurrences AS grouped_windows, reopen_count,"
                        + " round(min_health::numeric, 1) AS lowest_health, latency_ms, acknowledged_by,"
                        + " acknowledged_at, resolved_by, resolved_at, explanation"
                        + " FROM equipment.alert WHERE created_at >= ? AND created_at < ? AND " + ASSET
                        + " AND (CAST(? AS varchar) IS NULL OR severity = CAST(? AS varchar))"
                        + " AND (CAST(? AS varchar) IS NULL OR status = CAST(? AS varchar))"
                        + " ORDER BY created_at DESC LIMIT 5000",
                List.of("from", "to", "asset", "asset", "severity", "severity", "status", "status")));
        add(m, new ReportDef("alert-summary", "Alert summary by asset",
                "Alert counts, response times and lowest health per asset in the period.",
                List.of("asset_id", "alerts", "critical", "unresolved", "suppressed_duplicates", "mean_latency_ms",
                        "max_latency_ms", "lowest_health", "mean_minutes_to_acknowledge",
                        "mean_minutes_to_resolve"),
                List.of("period", "asset"), null,
                "SELECT asset_id, count(*) AS alerts, count(*) FILTER (WHERE severity = 'CRITICAL') AS critical,"
                        + " count(*) FILTER (WHERE status <> 'RESOLVED') AS unresolved,"
                        + " sum(reopen_count) AS suppressed_duplicates, round(avg(latency_ms)) AS mean_latency_ms,"
                        + " max(latency_ms) AS max_latency_ms, round(min(min_health)::numeric, 1) AS lowest_health,"
                        + " round((avg(extract(epoch FROM (acknowledged_at - created_at))) / 60.0)::numeric, 1)"
                        + " AS mean_minutes_to_acknowledge,"
                        + " round((avg(extract(epoch FROM (resolved_at - created_at))) / 60.0)::numeric, 1)"
                        + " AS mean_minutes_to_resolve"
                        + " FROM equipment.alert WHERE created_at >= ? AND created_at < ? AND " + ASSET
                        + " GROUP BY asset_id ORDER BY alerts DESC, asset_id",
                List.of("from", "to", "asset", "asset")));
        add(m, new ReportDef("alarm-load", "Alarm load: thresholds against fusion",
                "Daily count of fixed-threshold alarms against fused alerts, and the reduction achieved.",
                List.of("day", "threshold_alarms", "fusion_alerts", "reduction_pct"),
                List.of("period", "asset"), null,
                "SELECT day, sum(threshold_alarms) AS threshold_alarms, sum(fusion_alerts) AS fusion_alerts,"
                        + " CASE WHEN sum(threshold_alarms) > 0 THEN round(100.0 * (sum(threshold_alarms)"
                        + " - sum(fusion_alerts)) / sum(threshold_alarms), 1) END AS reduction_pct"
                        + " FROM equipment.v_alarm_load_daily"
                        + " WHERE (day::timestamp AT TIME ZONE 'UTC') >= date_trunc('day', ?::timestamptz)"
                        + " AND (day::timestamp AT TIME ZONE 'UTC') < ? AND " + ASSET
                        + " GROUP BY day ORDER BY day DESC",
                List.of("from", "to", "asset", "asset")));
        add(m, new ReportDef("health-trend", "Health trend (hourly)",
                "Average and lowest health index per asset for each hour in the period.",
                List.of("asset_id", "hour", "avg_health", "min_health", "anomalous_samples", "samples"),
                List.of("period", "asset"), null,
                "SELECT asset_id, hour, avg_health, min_health, anomalous_samples, samples"
                        + " FROM equipment.v_health_hourly WHERE hour >= ? AND hour < ? AND " + ASSET
                        + " ORDER BY hour DESC, asset_id LIMIT 5000",
                List.of("from", "to", "asset", "asset")));
        add(m, new ReportDef("mode-utilisation", "Operating mode utilisation",
                "Share of time each asset spent idle, under load and in transit, as detected from its sensors.",
                List.of("asset_id", "mode", "samples", "share_pct", "avg_health"),
                List.of("period", "asset"), null,
                "SELECT asset_id, coalesce(mode, 'UNKNOWN') AS mode, count(*) AS samples,"
                        + " round(100.0 * count(*) / sum(count(*)) OVER (PARTITION BY asset_id), 1) AS share_pct,"
                        + " round(avg(health_index)::numeric, 1) AS avg_health"
                        + " FROM equipment.health_sample WHERE ts >= ? AND ts < ? AND " + ASSET
                        + " GROUP BY asset_id, coalesce(mode, 'UNKNOWN') ORDER BY asset_id, samples DESC",
                List.of("from", "to", "asset", "asset")));
        add(m, new ReportDef("user-activity", "User activity (audit trail)",
                "Who did what and when: sign-ins, alert actions, role and setting changes, exports.",
                List.of("time", "actor", "action", "entity_type", "entity_id", "details"),
                List.of("period"), "AUDIT_VIEW",
                "SELECT ts AS time, actor, action, entity_type, entity_id, details FROM equipment.audit_log"
                        + " WHERE ts >= ? AND ts < ? ORDER BY ts DESC LIMIT 5000",
                List.of("from", "to")));
        return java.util.Collections.unmodifiableMap(m);
    }

    private static void add(Map<String, ReportDef> m, ReportDef d) {
        m.put(d.id(), d);
    }
}
