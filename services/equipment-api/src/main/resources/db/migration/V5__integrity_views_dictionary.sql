-- Database hardening: referential integrity, value checks, query indexes, reporting views and a data dictionary.
-- Plain SQL that runs on PostgreSQL 14 and later, including 18.

-- ---------------------------------------------------------------- referential integrity
ALTER TABLE equipment.health_sample      ADD CONSTRAINT fk_health_asset    FOREIGN KEY (asset_id) REFERENCES equipment.asset (asset_id);
ALTER TABLE equipment.alert              ADD CONSTRAINT fk_alert_asset     FOREIGN KEY (asset_id) REFERENCES equipment.asset (asset_id);
ALTER TABLE equipment.alert_policy_state ADD CONSTRAINT fk_policy_asset    FOREIGN KEY (asset_id) REFERENCES equipment.asset (asset_id);
ALTER TABLE equipment.threshold_alarm    ADD CONSTRAINT fk_threshold_asset FOREIGN KEY (asset_id) REFERENCES equipment.asset (asset_id);
ALTER TABLE equipment.ground_truth_event ADD CONSTRAINT fk_truth_asset     FOREIGN KEY (asset_id) REFERENCES equipment.asset (asset_id);

-- ---------------------------------------------------------------- value checks
ALTER TABLE equipment.asset_state
    ADD CONSTRAINT ck_state_mode   CHECK (mode IS NULL OR mode IN ('idle', 'load', 'transit')),
    ADD CONSTRAINT ck_state_health CHECK (health_index BETWEEN 0 AND 100),
    ADD CONSTRAINT ck_state_score  CHECK (score_ratio >= 0);
ALTER TABLE equipment.health_sample
    ADD CONSTRAINT ck_sample_health CHECK (health_index BETWEEN 0 AND 100);
ALTER TABLE equipment.alert
    ADD CONSTRAINT ck_alert_status   CHECK (status IN ('OPEN', 'ACKNOWLEDGED', 'RESOLVED')),
    ADD CONSTRAINT ck_alert_severity CHECK (severity IN ('MINOR', 'MAJOR', 'CRITICAL')),
    ADD CONSTRAINT ck_alert_counts   CHECK (occurrences >= 1 AND reopen_count >= 0),
    ADD CONSTRAINT ck_alert_health   CHECK (min_health BETWEEN 0 AND 100),
    ADD CONSTRAINT ck_alert_resolved CHECK (status <> 'RESOLVED' OR resolved_by IS NOT NULL);
ALTER TABLE equipment.ground_truth_event
    ADD CONSTRAINT ck_truth_interval CHECK (end_ts >= start_ts);
ALTER TABLE equipment.approval_request
    ADD CONSTRAINT ck_approval_status  CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    ADD CONSTRAINT ck_approval_decided CHECK (status = 'PENDING' OR decided_by IS NOT NULL),
    ADD CONSTRAINT ck_approval_checker CHECK (decided_by IS NULL OR lower(decided_by) <> lower(requested_by));
ALTER TABLE equipment.job_run
    ADD CONSTRAINT ck_job_status CHECK (status IN ('OK', 'FAILED'));
ALTER TABLE equipment.document
    ADD CONSTRAINT ck_document_entity CHECK (entity_type IN ('asset', 'alert')),
    ADD CONSTRAINT ck_document_size   CHECK (size_bytes BETWEEN 1 AND 10485760);

-- One pending approval per subject (the API checks this too; the database makes it certain).
CREATE UNIQUE INDEX uq_approval_pending ON equipment.approval_request (request_type, subject) WHERE status = 'PENDING';

-- ---------------------------------------------------------------- query indexes
CREATE INDEX ix_alert_unresolved   ON equipment.alert (asset_id) WHERE status <> 'RESOLVED';
CREATE INDEX ix_threshold_asset_ts ON equipment.threshold_alarm (asset_id, ts);
CREATE INDEX ix_health_ts_brin     ON equipment.health_sample USING brin (ts);
CREATE INDEX ix_audit_actor_ts     ON equipment.audit_log (actor, ts DESC);

-- ---------------------------------------------------------------- reporting views (read-only, for BI tools)
CREATE VIEW equipment.v_fleet_status AS
SELECT a.asset_id, a.name, a.asset_type, a.site,
       s.mode, s.health_index, s.score_ratio, s.anomalous, s.model_version, s.window_end, s.updated_at,
       CASE WHEN s.asset_id IS NULL                              THEN 'NO_DATA'
            WHEN s.updated_at < now() - interval '30 seconds'    THEN 'STALE'
            WHEN s.health_index >= 80                            THEN 'GOOD'
            WHEN s.health_index >= 50                            THEN 'WATCH'
            ELSE 'CRITICAL' END                                  AS status,
       (SELECT count(*) FROM equipment.alert al
         WHERE al.asset_id = a.asset_id AND al.status <> 'RESOLVED') AS unresolved_alerts
  FROM equipment.asset a
  LEFT JOIN equipment.asset_state s ON s.asset_id = a.asset_id;

CREATE VIEW equipment.v_alert_daily AS
SELECT date_trunc('day', created_at)::date          AS day,
       asset_id,
       count(*)                                     AS alerts,
       count(*) FILTER (WHERE severity = 'CRITICAL') AS critical_alerts,
       sum(occurrences)                             AS grouped_windows,
       sum(reopen_count)                            AS suppressed_duplicates,
       round(avg(latency_ms))                       AS mean_latency_ms,
       max(latency_ms)                              AS max_latency_ms,
       min(min_health)                              AS lowest_health
  FROM equipment.alert
 GROUP BY 1, 2;

CREATE VIEW equipment.v_alarm_load_daily AS
SELECT d.day, d.asset_id,
       coalesce(t.threshold_alarms, 0) AS threshold_alarms,
       coalesce(f.fusion_alerts, 0)    AS fusion_alerts
  FROM (SELECT date_trunc('day', ts)::date AS day, asset_id FROM equipment.threshold_alarm
        UNION
        SELECT date_trunc('day', trigger_window_end)::date, asset_id FROM equipment.alert) d
  LEFT JOIN (SELECT date_trunc('day', ts)::date AS day, asset_id, count(*) AS threshold_alarms
               FROM equipment.threshold_alarm GROUP BY 1, 2) t USING (day, asset_id)
  LEFT JOIN (SELECT date_trunc('day', trigger_window_end)::date AS day, asset_id, count(*) AS fusion_alerts
               FROM equipment.alert GROUP BY 1, 2) f USING (day, asset_id);

CREATE VIEW equipment.v_health_hourly AS
SELECT asset_id, date_trunc('hour', ts) AS hour,
       round(avg(health_index)::numeric, 1) AS avg_health,
       round(min(health_index)::numeric, 1) AS min_health,
       count(*) FILTER (WHERE anomalous)    AS anomalous_samples,
       count(*)                             AS samples
  FROM equipment.health_sample
 GROUP BY 1, 2;

-- ---------------------------------------------------------------- data dictionary
COMMENT ON SCHEMA equipment IS 'UC34 equipment-api: assets, health, alerts, comparison, audit and platform tables';
COMMENT ON TABLE equipment.asset              IS 'Reference data: one row per monitored machine';
COMMENT ON TABLE equipment.asset_state        IS 'Latest fused state per asset; overwritten every second';
COMMENT ON TABLE equipment.health_sample      IS 'Health index history, one sample per asset every 5 seconds; purged after retention.healthDays';
COMMENT ON TABLE equipment.alert              IS 'One row per fault episode on one asset: grouped, explained, with its lifecycle';
COMMENT ON TABLE equipment.alert_policy_state IS 'Alert policy memory per asset (k-of-n flags, clear counter, current alert)';
COMMENT ON TABLE equipment.threshold_alarm    IS 'Baseline: one row per fixed-threshold alarm; purged after retention.alarmDays';
COMMENT ON TABLE equipment.ground_truth_event IS 'Labelled fault intervals from the simulator; evaluation only, never read by scoring';
COMMENT ON TABLE equipment.audit_log          IS 'Who did what and when; never purged';
COMMENT ON TABLE equipment.notification       IS 'One notification per opened alert, plus daily summaries';
COMMENT ON TABLE equipment.approval_request   IS 'Maker-checker requests for model activation';
COMMENT ON TABLE equipment.app_setting        IS 'Runtime settings and feature flags that override deployment defaults';
COMMENT ON TABLE equipment.job_run            IS 'History of background job runs';
COMMENT ON TABLE equipment.document           IS 'Metadata of files attached to assets and alerts; bytes are in object storage';
COMMENT ON COLUMN equipment.asset_state.health_index  IS '0-100; 100 is normal for this asset in its current mode';
COMMENT ON COLUMN equipment.asset_state.score_ratio   IS 'Anomaly distance divided by the learned limit; above 1.0 is abnormal';
COMMENT ON COLUMN equipment.asset_state.contributions IS 'JSON object: share of the anomaly score per sensor, summing to 1';
COMMENT ON COLUMN equipment.asset_state.sensors       IS 'JSON object: latest 10-second median per sensor';
COMMENT ON COLUMN equipment.alert.active              IS 'True while the abnormal condition is present; independent of status';
COMMENT ON COLUMN equipment.alert.drivers             IS 'JSON object: smoothed sensor contribution shares for the episode';
COMMENT ON COLUMN equipment.alert.trigger_window_end  IS 'End of the window that opened the alert (event time)';
COMMENT ON COLUMN equipment.alert.latency_ms          IS 'created_at minus trigger_window_end';
COMMENT ON COLUMN equipment.alert.occurrences         IS 'Anomalous windows grouped into this alert';
COMMENT ON COLUMN equipment.alert.reopen_count        IS 'Times the alert re-opened within the cooldown instead of a new alert';
COMMENT ON COLUMN equipment.alert.version             IS 'Optimistic-locking counter';
COMMENT ON COLUMN equipment.alert_policy_state.flags  IS 'Bit field: anomalous flag of the last n windows, newest in bit 0';
COMMENT ON COLUMN equipment.document.object_key       IS 'Key of the file in the MinIO bucket "documents"';
COMMENT ON VIEW equipment.v_fleet_status     IS 'Reporting: every asset with its live state, status band and unresolved alert count';
COMMENT ON VIEW equipment.v_alert_daily      IS 'Reporting: alerts per day and asset with latency and suppression figures';
COMMENT ON VIEW equipment.v_alarm_load_daily IS 'Reporting: threshold alarms versus fusion alerts per day and asset';
COMMENT ON VIEW equipment.v_health_hourly    IS 'Reporting: hourly average and minimum health per asset';

-- ---------------------------------------------------------------- read-only reporting access
-- For BI tools. Granted only when the role exists (the deployment's init script and database/install.sh create it).
-- No access to settings, policy internals, documents, approvals, the audit trail or the device registry.
DO $$
BEGIN
  IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'uc34_readonly') THEN
    GRANT USAGE ON SCHEMA equipment TO uc34_readonly;
    GRANT SELECT ON equipment.v_fleet_status, equipment.v_alert_daily, equipment.v_alarm_load_daily,
                    equipment.v_health_hourly, equipment.asset, equipment.alert, equipment.health_sample,
                    equipment.threshold_alarm, equipment.notification TO uc34_readonly;
  END IF;
END $$;
