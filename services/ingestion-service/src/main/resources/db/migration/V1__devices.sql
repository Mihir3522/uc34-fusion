-- DOM-01 device registry. Only SHA-256 hashes of device keys are stored.
CREATE TABLE IF NOT EXISTS ingestion.device (
    device_id    VARCHAR(64) PRIMARY KEY,
    asset_id     VARCHAR(32) NOT NULL,
    key_hash     VARCHAR(64) NOT NULL,
    enabled      BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_seen_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS ix_device_asset ON ingestion.device (asset_id);
