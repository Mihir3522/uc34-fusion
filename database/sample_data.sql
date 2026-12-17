-- Illustrative sample data for exploring the schema and views without the live stream. Not measured results.
INSERT INTO equipment.asset_state (asset_id, mode, mode_confidence, health_index, score_ratio, anomalous, contributions, sensors, model_version, window_end, updated_at)
SELECT a.asset_id,
       CASE WHEN a.asset_id LIKE 'MOB%' AND right(a.asset_id, 1) IN ('2', '5', '8') THEN 'transit'
            WHEN right(a.asset_id, 1) IN ('1', '3', '9') THEN 'idle' ELSE 'load' END,
       0.97,
       CASE a.asset_id WHEN 'PMP-07' THEN 22 WHEN 'MOB-04' THEN 71 ELSE 90 + (ascii(right(a.asset_id, 1)) % 9) END,
       CASE a.asset_id WHEN 'PMP-07' THEN 3.4 WHEN 'MOB-04' THEN 1.2 ELSE 0.2 END,
       a.asset_id = 'PMP-07',
       CASE a.asset_id WHEN 'PMP-07' THEN '{"vibration":0.36,"current":0.08,"pressure":0.04,"temperature":0.52}'
                       ELSE '{"vibration":0.3,"current":0.25,"pressure":0.25,"temperature":0.2}' END,
       '{"vibration":2.4,"current":48.0,"pressure":6.1,"temperature":54.0,"speed":0.0}',
       'v-sample', now() - interval '2 seconds', now()
  FROM equipment.asset a
ON CONFLICT (asset_id) DO NOTHING;

INSERT INTO equipment.health_sample (asset_id, ts, health_index, score_ratio, mode, anomalous)
SELECT a.asset_id, t,
       CASE WHEN a.asset_id = 'PMP-07' AND t > now() - interval '6 minutes'
            THEN greatest(20, 97 - extract(epoch FROM t - (now() - interval '6 minutes')) * 0.22)
            ELSE 93 + 4 * sin(extract(epoch FROM t) / 700 + ascii(right(a.asset_id, 1))) END,
       0.3, 'load', a.asset_id = 'PMP-07' AND t > now() - interval '4 minutes'
  FROM equipment.asset a, generate_series(now() - interval '2 hours', now(), interval '1 minute') t;

INSERT INTO equipment.alert (asset_id, status, active, severity, mode, primary_driver, drivers, explanation, hypothesis,
                             trigger_window_end, created_at, last_seen_at, occurrences, reopen_count, peak_ratio, min_health, latency_ms, model_version, acknowledged_by, acknowledged_at)
VALUES ('PMP-07', 'OPEN', true, 'CRITICAL', 'load', 'temperature', '{"temperature":0.52,"vibration":0.36,"current":0.08,"pressure":0.04}',
        'Abnormal combination in LOAD mode (3.4x normal limit), driven by bearing temperature (52%) and vibration (36%). Pattern is consistent with bearing wear / lubrication loss.',
        'bearing wear / lubrication loss', now() - interval '6 minutes', now() - interval '6 minutes' + interval '1.1 seconds', now(), 342, 0, 3.4, 22, 1100, 'v-sample', NULL, NULL),
       ('MOB-04', 'ACKNOWLEDGED', true, 'MAJOR', 'load', 'pressure', '{"pressure":0.61,"vibration":0.27,"current":0.10,"temperature":0.02}',
        'Abnormal combination in LOAD mode (1.8x normal limit), driven by discharge pressure (61%) and vibration (27%). Pattern is consistent with cavitation (check suction side).',
        'cavitation (check suction side)', now() - interval '11 minutes', now() - interval '11 minutes' + interval '1.8 seconds', now(), 410, 1, 1.8, 48, 1800, 'v-sample', 'operator', now() - interval '9 minutes');

INSERT INTO equipment.threshold_alarm (asset_id, sensor, ts, value, limit_value, direction)
SELECT a.asset_id, (ARRAY['vibration', 'current', 'pressure', 'temperature'])[1 + (g % 4)],
       now() - (g * interval '40 seconds'), 5.1, 4.5, 'HIGH'
  FROM equipment.asset a, generate_series(1, 30) g
 WHERE a.asset_id LIKE 'MOB%' OR g % 5 = 0;

INSERT INTO equipment.audit_log (ts, actor, action, entity_type, entity_id, details)
VALUES (now() - interval '20 minutes', 'operator', 'session.sign-in', 'user', 'operator', '{"roles":["OPERATOR"]}'),
       (now() - interval '6 minutes', 'system', 'alert.create', 'alert', '1', '{"assetId":"PMP-07"}'),
       (now() - interval '9 minutes', 'operator', 'alert.acknowledge', 'alert', '2', '{"assetId":"MOB-04","note":"Crew checking suction strainer"}');
