-- Configuration & Feature Flags, Scheduler & Background Jobs, File & Document Management.
CREATE TABLE equipment.app_setting (
    setting_key   VARCHAR(64) PRIMARY KEY,
    setting_value VARCHAR(256) NOT NULL,
    updated_by    VARCHAR(64),
    updated_at    TIMESTAMPTZ
);

CREATE TABLE equipment.job_run (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    job_name     VARCHAR(64) NOT NULL,
    triggered_by VARCHAR(64) NOT NULL,
    started_at   TIMESTAMPTZ NOT NULL,
    finished_at  TIMESTAMPTZ,
    status       VARCHAR(16) NOT NULL,
    detail       TEXT
);
CREATE INDEX ix_job_run_started ON equipment.job_run (started_at DESC);

CREATE TABLE equipment.document (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    entity_type  VARCHAR(16)  NOT NULL,
    entity_id    VARCHAR(32)  NOT NULL,
    filename     VARCHAR(128) NOT NULL,
    content_type VARCHAR(64)  NOT NULL,
    size_bytes   BIGINT       NOT NULL,
    object_key   VARCHAR(128) NOT NULL,
    uploaded_by  VARCHAR(64)  NOT NULL,
    uploaded_at  TIMESTAMPTZ  NOT NULL
);
CREATE INDEX ix_document_entity ON equipment.document (entity_type, entity_id);
