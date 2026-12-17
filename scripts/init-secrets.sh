#!/usr/bin/env bash
# Generates deploy/.env with random secrets. Run once per environment; the file is git-ignored.
#   ./scripts/init-secrets.sh http://<server-ip>:9080
set -euo pipefail
BASE_URL="${1:-http://localhost:9080}"
OUT="$(dirname "$0")/../deploy/.env"
if [[ -f "$OUT" && "${FORCE:-0}" != "1" ]]; then echo "$OUT exists (FORCE=1 to overwrite)"; exit 0; fi
r() { openssl rand -hex "${1:-24}"; }
umask 077
cat > "$OUT" <<ENV
# Generated $(date -u +%FT%TZ) — DO NOT COMMIT
PUBLIC_BASE_URL=${BASE_URL}
POSTGRES_PASSWORD=$(r)
DB_INGESTION_PASSWORD=$(r)
DB_EQUIPMENT_PASSWORD=$(r)
DB_KEYCLOAK_PASSWORD=$(r)
DB_READONLY_PASSWORD=$(r)
KEYCLOAK_ADMIN_PASSWORD=$(r 12)
VALKEY_PASSWORD=$(r)
MINIO_ROOT_USER=uc34minio
MINIO_ROOT_PASSWORD=$(r)
DEVICE_BOOTSTRAP_SECRET=$(r 32)
SIM_CONTROL_TOKEN=$(r)
GRAFANA_ADMIN_PASSWORD=$(r 12)
MQTT_SERVICE_PASSWORD=$(r)
KC_ADMIN_SVC_SECRET=$(r 32)
DEMO_OPERATOR_PASSWORD=$(r 8)
DEMO_ENGINEER_PASSWORD=$(r 8)
DEMO_MANAGER_PASSWORD=$(r 8)
DEMO_ADMIN_PASSWORD=$(r 8)
IMAGE_TAG=1.0.0
ENV
echo "Wrote $OUT"
echo "Demo sign-ins (also in $OUT): operator / engineer / manager / admin"
