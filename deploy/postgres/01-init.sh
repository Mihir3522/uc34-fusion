#!/bin/bash
# One database, one login + schema per service (least privilege); separate DB for Keycloak.
set -euo pipefail
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" <<SQL
CREATE ROLE ingestion LOGIN PASSWORD '${DB_INGESTION_PASSWORD}';
CREATE ROLE equipment LOGIN PASSWORD '${DB_EQUIPMENT_PASSWORD}';
CREATE SCHEMA ingestion AUTHORIZATION ingestion;
CREATE SCHEMA equipment AUTHORIZATION equipment;
REVOKE ALL ON SCHEMA public FROM PUBLIC;
CREATE ROLE keycloak LOGIN PASSWORD '${DB_KEYCLOAK_PASSWORD}';
CREATE DATABASE keycloak OWNER keycloak;
SQL
