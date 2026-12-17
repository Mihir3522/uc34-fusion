#!/usr/bin/env bash
# Restores a backup made by scripts/backup.sh. This REPLACES the current data.
#   bash scripts/restore.sh backups/<timestamp>
set -euo pipefail
cd "$(dirname "$0")/.."
SRC="${1:?usage: restore.sh <backup-folder>}"
( cd "$SRC" && sha256sum -c SHA256SUMS )
read -r -p "Restore from $SRC and replace current data? Type yes: " ok; [[ "$ok" == yes ]] || exit 1
DC=(docker compose -f deploy/docker-compose.yml --env-file deploy/.env)
"${DC[@]}" stop equipment-api ingestion-service fusion-engine keycloak simulator
"${DC[@]}" exec -T postgres pg_restore -U postgres --clean --if-exists -d uc34 < "$SRC/uc34.dump"
"${DC[@]}" exec -T postgres pg_restore -U postgres --clean --if-exists -d keycloak < "$SRC/keycloak.dump"
"${DC[@]}" exec -T minio sh -c 'rm -rf /data/* /data/.minio.sys && tar -C /data -xf -' < "$SRC/minio-data.tar"
"${DC[@]}" restart minio
"${DC[@]}" start keycloak ingestion-service fusion-engine equipment-api simulator
echo "Restore complete"
