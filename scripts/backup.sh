#!/usr/bin/env bash
# Backup, Recovery & Retention: full backup of the PostgreSQL databases and the MinIO object store
# (model bundles and documents). Keeps the newest $KEEP backups (default 14).
#   bash scripts/backup.sh [backup-dir]         # schedule daily with cron, e.g.  30 1 * * *  bash /opt/uc34/scripts/backup.sh
set -euo pipefail
cd "$(dirname "$0")/.."
DEST="${1:-backups}"; KEEP="${KEEP:-14}"
DC=(docker compose -f deploy/docker-compose.yml --env-file deploy/.env)
STAMP="$(date -u +%Y%m%dT%H%M%SZ)"; OUT="$DEST/$STAMP"
mkdir -p "$OUT"
"${DC[@]}" exec -T postgres pg_dump -U postgres -Fc uc34 > "$OUT/uc34.dump"
"${DC[@]}" exec -T postgres pg_dump -U postgres -Fc keycloak > "$OUT/keycloak.dump"
"${DC[@]}" exec -T minio tar -C /data -cf - . > "$OUT/minio-data.tar"
( cd "$OUT" && sha256sum uc34.dump keycloak.dump minio-data.tar > SHA256SUMS )
ls -1d "$DEST"/*/ 2>/dev/null | sort | head -n -"$KEEP" | xargs -r rm -rf
echo "Backup written to $OUT"
