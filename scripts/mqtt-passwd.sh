#!/usr/bin/env bash
# Builds deploy/mosquitto/passwd: one entry per device (password = derived device key) + the ingestion account.
set -euo pipefail
source "$(dirname "$0")/../deploy/.env"
OUT="$(dirname "$0")/../deploy/mosquitto/passwd"
: > "$OUT"
for a in PMP-{01..10} MOB-{01..10}; do
  key=$(printf '%s' "dev-$a" | openssl dgst -sha256 -hmac "$DEVICE_BOOTSTRAP_SECRET" -r | cut -d' ' -f1)
  echo "dev-$a:$key" >> "$OUT"
done
echo "ingestion:$MQTT_SERVICE_PASSWORD" >> "$OUT"
docker run --rm -v "$(cd "$(dirname "$OUT")" && pwd)":/m eclipse-mosquitto:2 mosquitto_passwd -U /m/passwd
chmod 600 "$OUT"
echo "Wrote $OUT"
