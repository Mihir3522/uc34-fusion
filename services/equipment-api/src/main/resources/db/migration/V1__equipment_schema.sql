-- DOM-05 / DOM-06 data model (owned by equipment-api). JSON payloads are stored as text.
CREATE TABLE equipment.asset (
    asset_id   VARCHAR(32) PRIMARY KEY,
    name       VARCHAR(128) NOT NULL,
    asset_type VARCHAR(32)  NOT NULL,
    site       VARCHAR(64)
);

CREATE TABLE equipment.asset_state (
    asset_id        VARCHAR(32) PRIMARY KEY REFERENCES equipment.asset (asset_id),
    mode            VARCHAR(16),
    mode_confidence DOUBLE PRECISION NOT NULL DEFAULT 0,
    health_index    DOUBLE PRECISION NOT NULL DEFAULT 100,
    score_ratio     DOUBLE PRECISION NOT NULL DEFAULT 0,
    anomalous       BOOLEAN NOT NULL DEFAULT FALSE,
    contributions   TEXT,
    sensors         TEXT,
    model_version   VARCHAR(64),
    window_end      TIMESTAMPTZ,
    updated_at      TIMESTAMPTZ
);

CREATE TABLE equipment.health_sample (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    asset_id     VARCHAR(32) NOT NULL,
    ts           TIMESTAMPTZ NOT NULL,
    health_index DOUBLE PRECISION NOT NULL,
    score_ratio  DOUBLE PRECISION NOT NULL,
    mode         VARCHAR(16),
    anomalous    BOOLEAN NOT NULL
);
CREATE INDEX ix_health_asset_ts ON equipment.health_sample (asset_id, ts);

CREATE TABLE equipment.alert (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    asset_id           VARCHAR(32) NOT NULL,
    status             VARCHAR(16) NOT NULL,
    active             BOOLEAN NOT NULL,
    severity           VARCHAR(16) NOT NULL,
    mode               VARCHAR(16),
    primary_driver     VARCHAR(32),
    drivers            TEXT,
    explanation        TEXT,
    hypothesis         VARCHAR(128),
    trigger_window_end TIMESTAMPTZ NOT NULL,
    created_at         TIMESTAMPTZ NOT NULL,
    last_seen_at       TIMESTAMPTZ,
    cleared_at         TIMESTAMPTZ,
    occurrences        INTEGER NOT NULL DEFAULT 1,
    reopen_count       INTEGER NOT NULL DEFAULT 0,
    peak_ratio         DOUBLE PRECISION NOT NULL DEFAULT 0,
    min_health         DOUBLE PRECISION NOT NULL DEFAULT 100,
    latency_ms         BIGINT NOT NULL DEFAULT 0,
    model_version      VARCHAR(64),
    acknowledged_by    VARCHAR(64),
    acknowledged_at    TIMESTAMPTZ,
    resolved_by        VARCHAR(64),
    resolved_at        TIMESTAMPTZ,
    note               TEXT,
    version            BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX ix_alert_asset_created ON equipment.alert (asset_id, created_at DESC);
CREATE INDEX ix_alert_status ON equipment.alert (status);
CREATE INDEX ix_alert_trigger ON equipment.alert (trigger_window_end);

CREATE TABLE equipment.alert_policy_state (
    asset_id       VARCHAR(32) PRIMARY KEY,
    flags          INTEGER NOT NULL DEFAULT 0,
    normal_run     INTEGER NOT NULL DEFAULT 0,
    active         BOOLEAN NOT NULL DEFAULT FALSE,
    cleared_at_ms  BIGINT,
    alert_id       BIGINT,
    last_sample_ms BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE equipment.threshold_alarm (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    asset_id    VARCHAR(32) NOT NULL,
    sensor      VARCHAR(32) NOT NULL,
    ts          TIMESTAMPTZ NOT NULL,
    value       DOUBLE PRECISION NOT NULL,
    limit_value DOUBLE PRECISION NOT NULL,
    direction   VARCHAR(8)
);
CREATE INDEX ix_threshold_ts ON equipment.threshold_alarm (ts);

CREATE TABLE equipment.ground_truth_event (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    asset_id   VARCHAR(32) NOT NULL,
    fault_type VARCHAR(32) NOT NULL,
    start_ts   TIMESTAMPTZ NOT NULL,
    end_ts     TIMESTAMPTZ NOT NULL,
    severity   DOUBLE PRECISION,
    CONSTRAINT uq_gt UNIQUE (asset_id, start_ts)
);

CREATE TABLE equipment.audit_log (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ts          TIMESTAMPTZ NOT NULL,
    actor       VARCHAR(64) NOT NULL,
    action      VARCHAR(64) NOT NULL,
    entity_type VARCHAR(32),
    entity_id   VARCHAR(64),
    details     TEXT
);
CREATE INDEX ix_audit_ts ON equipment.audit_log (ts DESC);
