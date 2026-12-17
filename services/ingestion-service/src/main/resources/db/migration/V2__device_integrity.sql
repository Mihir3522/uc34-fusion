-- Device registry hardening and data dictionary. Runs on PostgreSQL 14 and later, including 18.
ALTER TABLE ingestion.device
    ADD CONSTRAINT ck_device_key_hash CHECK (key_hash ~ '^[0-9a-f]{64}$');
CREATE INDEX IF NOT EXISTS ix_device_enabled ON ingestion.device (enabled) WHERE NOT enabled;
COMMENT ON SCHEMA ingestion IS 'UC34 ingestion-service: device registry';
COMMENT ON TABLE ingestion.device IS 'One row per device allowed to send telemetry; bound to exactly one asset';
COMMENT ON COLUMN ingestion.device.key_hash IS 'SHA-256 (hex) of the device API key; the key itself is never stored';
COMMENT ON COLUMN ingestion.device.last_seen_at IS 'Updated at most every 30 seconds while the device sends data';
