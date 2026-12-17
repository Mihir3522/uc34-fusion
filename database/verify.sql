-- Self-check of the installed database. Every statement in a DO block that should fail must fail.
-- Run:  psql -v ON_ERROR_STOP=1 -d uc34 -f database/verify.sql      (as the equipment role or a superuser)
\set QUIET on
DO $$
DECLARE n int; failed int := 0;
BEGIN
  -- structure
  SELECT count(*) INTO n FROM information_schema.tables WHERE table_schema = 'equipment' AND table_type = 'BASE TABLE';
  IF n <> 15 THEN RAISE EXCEPTION 'expected 15 equipment tables, found %', n; END IF;
  SELECT count(*) INTO n FROM equipment.asset;
  IF n <> 20 THEN RAISE EXCEPTION 'expected 20 assets, found %', n; END IF;
  SELECT count(*) INTO n FROM equipment.v_fleet_status;
  IF n <> 20 THEN RAISE EXCEPTION 'v_fleet_status should list 20 assets, found %', n; END IF;

  -- each of these must be refused
  BEGIN INSERT INTO equipment.health_sample (asset_id, ts, health_index, score_ratio, mode, anomalous) VALUES ('NOPE-01', now(), 50, 0, 'load', false);
        failed := failed + 1; RAISE NOTICE 'NOT refused: unknown asset'; EXCEPTION WHEN foreign_key_violation THEN NULL; END;
  BEGIN INSERT INTO equipment.health_sample (asset_id, ts, health_index, score_ratio, mode, anomalous) VALUES ('PMP-01', now(), 140, 0, 'load', false);
        failed := failed + 1; RAISE NOTICE 'NOT refused: health 140'; EXCEPTION WHEN check_violation THEN NULL; END;
  BEGIN INSERT INTO equipment.alert (asset_id, status, active, severity, trigger_window_end, created_at) VALUES ('PMP-01', 'CLOSED', true, 'MAJOR', now(), now());
        failed := failed + 1; RAISE NOTICE 'NOT refused: bad status'; EXCEPTION WHEN check_violation THEN NULL; END;
  BEGIN INSERT INTO equipment.alert (asset_id, status, active, severity, trigger_window_end, created_at) VALUES ('PMP-01', 'RESOLVED', false, 'MAJOR', now(), now());
        failed := failed + 1; RAISE NOTICE 'NOT refused: resolved without resolver'; EXCEPTION WHEN check_violation THEN NULL; END;
  BEGIN INSERT INTO equipment.approval_request (request_type, subject, status, requested_by, requested_at, decided_by) VALUES ('MODEL_ACTIVATION', 'v-x', 'APPROVED', 'engineer', now(), 'Engineer');
        failed := failed + 1; RAISE NOTICE 'NOT refused: self-approval'; EXCEPTION WHEN check_violation THEN NULL; END;
  BEGIN INSERT INTO equipment.approval_request (request_type, subject, status, requested_by, requested_at) VALUES ('MODEL_ACTIVATION', 'v-dup', 'PENDING', 'a', now()), ('MODEL_ACTIVATION', 'v-dup', 'PENDING', 'b', now());
        failed := failed + 1; RAISE NOTICE 'NOT refused: two pending approvals'; EXCEPTION WHEN unique_violation THEN NULL; END;
  BEGIN INSERT INTO equipment.document (entity_type, entity_id, filename, content_type, size_bytes, object_key, uploaded_by, uploaded_at) VALUES ('user', '1', 'a.pdf', 'application/pdf', 10, 'k', 'x', now());
        failed := failed + 1; RAISE NOTICE 'NOT refused: document on a user'; EXCEPTION WHEN check_violation THEN NULL; END;
  BEGIN INSERT INTO equipment.ground_truth_event (asset_id, fault_type, start_ts, end_ts) VALUES ('PMP-01', 'bearing_wear', now(), now() - interval '1 minute');
        failed := failed + 1; RAISE NOTICE 'NOT refused: fault ending before it starts'; EXCEPTION WHEN check_violation THEN NULL; END;
  BEGIN INSERT INTO equipment.custom_role (name, title, permissions, created_by) VALUES ('ADMIN', 'Second admin', 'ALERT_ACK', 'x');
        failed := failed + 1; RAISE NOTICE 'NOT refused: custom role named like a built-in role'; EXCEPTION WHEN check_violation THEN NULL; END;
  BEGIN INSERT INTO equipment.custom_role (name, title, permissions, created_by) VALUES ('NO_RIGHTS', 'No rights', '', 'x');
        failed := failed + 1; RAISE NOTICE 'NOT refused: custom role without permissions'; EXCEPTION WHEN check_violation THEN NULL; END;
  BEGIN INSERT INTO equipment.user_custom_role (username, role_name, assigned_by) VALUES ('operator', 'NO_SUCH_ROLE', 'x');
        failed := failed + 1; RAISE NOTICE 'NOT refused: assignment of an unknown role'; EXCEPTION WHEN foreign_key_violation THEN NULL; END;
  IF failed > 0 THEN RAISE EXCEPTION '% integrity checks did not hold', failed; END IF;

  -- a valid lifecycle must be accepted
  INSERT INTO equipment.alert (asset_id, status, active, severity, trigger_window_end, created_at) VALUES ('PMP-02', 'OPEN', true, 'MINOR', now(), now());
  UPDATE equipment.alert SET status = 'RESOLVED', resolved_by = 'engineer', resolved_at = now() WHERE asset_id = 'PMP-02' AND severity = 'MINOR' AND status = 'OPEN';
  DELETE FROM equipment.alert WHERE asset_id = 'PMP-02' AND severity = 'MINOR' AND resolved_by = 'engineer';
  RAISE NOTICE 'verify.sql: all checks passed';
END $$;
