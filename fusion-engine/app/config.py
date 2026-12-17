"""Runtime configuration — environment variables only (no secrets in code)."""
from __future__ import annotations

import os
from dataclasses import dataclass


def _b(name: str, default: str = "false") -> bool:
    return os.getenv(name, default).lower() in ("1", "true", "yes")


@dataclass(frozen=True)
class Settings:
    kafka_bootstrap: str = os.getenv("KAFKA_BOOTSTRAP", "kafka:9092")
    kafka_group: str = os.getenv("KAFKA_GROUP", "fusion-engine")
    topic_raw: str = os.getenv("TOPIC_TELEMETRY_RAW", "telemetry.raw")
    topic_windows: str = os.getenv("TOPIC_FUSION_WINDOWS", "fusion.windows")
    topic_baseline: str = os.getenv("TOPIC_BASELINE_ALARMS", "baseline.alarms")
    kafka_enabled: bool = _b("KAFKA_ENABLED", "true")

    minio_endpoint: str = os.getenv("MINIO_ENDPOINT", "minio:9000")
    minio_access_key: str = os.getenv("MINIO_ACCESS_KEY", "")
    minio_secret_key: str = os.getenv("MINIO_SECRET_KEY", "")
    minio_bucket: str = os.getenv("MINIO_BUCKET", "models")
    minio_secure: bool = _b("MINIO_SECURE")
    model_dir: str = os.getenv("MODEL_DIR", "/data/models")

    oidc_issuer: str = os.getenv("OIDC_ISSUER", "http://keycloak:8080/realms/uc34")
    oidc_jwks_url: str = os.getenv("OIDC_JWKS_URL", "http://keycloak:8080/realms/uc34/protocol/openid-connect/certs")
    oidc_audience: str = os.getenv("OIDC_AUDIENCE", "uc34-api")
    auth_disabled: bool = _b("AUTH_DISABLED")  # tests only; refused when APP_ENV=prod

    allowed_lateness_s: float = float(os.getenv("ALLOWED_LATENESS_S", "1.0"))
    bootstrap_train_hours: float = float(os.getenv("BOOTSTRAP_TRAIN_HOURS", "4"))
    bootstrap_eval_hours: float = float(os.getenv("BOOTSTRAP_EVAL_HOURS", "24"))
    app_env: str = os.getenv("APP_ENV", "dev")


settings = Settings()
if settings.auth_disabled and settings.app_env == "prod":
    raise RuntimeError("AUTH_DISABLED is not allowed when APP_ENV=prod")
