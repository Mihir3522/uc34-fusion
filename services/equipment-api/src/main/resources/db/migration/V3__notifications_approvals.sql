-- Notification Service and Workflow & Approval (maker-checker).
CREATE TABLE equipment.notification (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ts             TIMESTAMPTZ NOT NULL,
    asset_id       VARCHAR(32) NOT NULL,
    alert_id       BIGINT,
    severity       VARCHAR(16),
    message        TEXT,
    webhook_status VARCHAR(16)
);
CREATE INDEX ix_notification_ts ON equipment.notification (ts DESC);

CREATE TABLE equipment.approval_request (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    request_type VARCHAR(32)  NOT NULL,
    subject      VARCHAR(128) NOT NULL,
    status       VARCHAR(16)  NOT NULL,
    requested_by VARCHAR(64)  NOT NULL,
    requested_at TIMESTAMPTZ  NOT NULL,
    decided_by   VARCHAR(64),
    decided_at   TIMESTAMPTZ,
    note         TEXT,
    version      BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX ix_approval_requested ON equipment.approval_request (requested_at DESC);
