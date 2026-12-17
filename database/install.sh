#!/usr/bin/env bash
# Builds the complete UC34 database on any PostgreSQL 14+ server (target: PostgreSQL 18) with psql only.
# The application does NOT need this: on start-up each service creates and upgrades its own schema with
# Flyway. Use this script for a standalone database: review, reporting, a hosted PostgreSQL, or training.
#
#   export PGHOST=... PGPORT=5432 PGUSER=postgres PGPASSWORD=...        # a superuser or database owner
#   export DB_INGESTION_PASSWORD=... DB_EQUIPMENT_PASSWORD=... DB_READONLY_PASSWORD=...
#   bash database/install.sh [database-name] [--sample-data]
set -euo pipefail
cd "$(dirname "$0")/.."
DB="${1:-uc34}"; SAMPLE="${2:-}"
: "${DB_INGESTION_PASSWORD:?set DB_INGESTION_PASSWORD}" "${DB_EQUIPMENT_PASSWORD:?set DB_EQUIPMENT_PASSWORD}" "${DB_READONLY_PASSWORD:?set DB_READONLY_PASSWORD}"
P=(psql -v ON_ERROR_STOP=1 -q)
if ! "${P[@]}" -d postgres -Atc "select 1 from pg_database where datname='${DB}'" | grep -q 1; then
  "${P[@]}" -d postgres -c "create database \"${DB}\""
fi
"${P[@]}" -d "$DB" -v ing="$DB_INGESTION_PASSWORD" -v eq="$DB_EQUIPMENT_PASSWORD" -v ro="$DB_READONLY_PASSWORD" -f database/00_roles_and_schemas.sql
E=services/equipment-api/src/main/resources/db/migration
I=services/ingestion-service/src/main/resources/db/migration
for f in "$I"/V1__*.sql "$I"/V2__*.sql; do "${P[@]}" -d "$DB" -c "set role ingestion" -f "$f"; done
for f in "$E"/V1__*.sql "$E"/V2__*.sql "$E"/V3__*.sql "$E"/V4__*.sql "$E"/V5__*.sql "$E"/V6__*.sql; do "${P[@]}" -d "$DB" -c "set role equipment" -f "$f"; done
if [[ "$SAMPLE" == "--sample-data" ]]; then "${P[@]}" -d "$DB" -c "set role equipment" -f database/sample_data.sql; fi
"${P[@]}" -d "$DB" -Atc "select 'tables: '||count(*) from information_schema.tables where table_schema in ('equipment','ingestion') and table_type='BASE TABLE'" \
  -c "select 'views: '||count(*) from information_schema.views where table_schema='equipment'" \
  -c "select 'server: '||current_setting('server_version')"
echo "Database ${DB} is ready."
