# UC34 database (PostgreSQL 18, open source)

The whole database layer of the system: two service schemas, a read-only reporting role, integrity rules in the database itself, reporting views and a data dictionary. No extensions and no paid features are used.

**Tested on PostgreSQL 18.7** (17 Dec 2026): full install, `verify.sql`, the deployment init script, the server settings, and the statements the application runs. The same scripts also run on PostgreSQL 16.

## How the database is created

| Situation | What creates it |
|---|---|
| The deployed system | Nothing to do. `deploy/postgres/01-init.sh` creates roles and schemas on first start; each Java service then creates and upgrades its own tables with Flyway. |
| A standalone database (review, reporting, a hosted PostgreSQL, training) | `bash database/install.sh [name] [--sample-data]` with `psql`. |

Do not run `install.sh` against the database the deployed services will use: Flyway expects to create the tables itself.

```bash
export PGHOST=... PGPORT=5432 PGUSER=postgres PGPASSWORD=...
export DB_INGESTION_PASSWORD=... DB_EQUIPMENT_PASSWORD=... DB_READONLY_PASSWORD=...
bash database/install.sh uc34 --sample-data
psql -v ON_ERROR_STOP=1 -d uc34 -f database/verify.sql        # prints "all checks passed"
```

## Files

| File | Purpose |
|---|---|
| `install.sh` | Builds the complete database with `psql` |
| `00_roles_and_schemas.sql` | Roles, schemas, privileges |
| `../services/*/src/main/resources/db/migration/V*.sql` | The schema itself (Flyway migrations; the single source of truth) |
| `schema.sql` | The complete schema in one file, for reading. Generated; do not edit |
| `sample_data.sql` | Illustrative rows for exploring the views. Not measured results |
| `verify.sql` | Self-check: structure, eleven integrity rules that must refuse bad data, one valid lifecycle |

## Roles

| Role | Can do |
|---|---|
| `ingestion` | Owns schema `ingestion` only |
| `equipment` | Owns schema `equipment` only |
| `uc34_readonly` | Read-only, 10 connections, 30 s statement timeout. Sees the four views and `asset`, `alert`, `health_sample`, `threshold_alarm`, `notification`. No access to devices, settings, approvals, documents or the audit trail |
| `keycloak` | Owns the separate `keycloak` database (users and passwords) |

## Tables

```mermaid
erDiagram
  asset ||--o| asset_state : "latest state"
  asset ||--o{ health_sample : "history"
  asset ||--o{ alert : "fault episodes"
  asset ||--o| alert_policy_state : "policy memory"
  asset ||--o{ threshold_alarm : "baseline alarms"
  asset ||--o{ ground_truth_event : "labelled faults"
  alert ||--o{ notification : "announces"
  alert_policy_state }o--o| alert : "current alert"
  asset { varchar asset_id PK }
  alert { bigint id PK }
```

Schema `equipment` (15 tables): `asset`, `asset_state`, `health_sample`, `alert`, `alert_policy_state`, `threshold_alarm`, `ground_truth_event`, `audit_log`, `notification`, `approval_request`, `app_setting`, `job_run`, `document`, `custom_role`, `user_custom_role` (V6: administrator-defined roles and who holds them).
Schema `ingestion` (1 table): `device`.

Every table, and the less obvious columns, carry a `COMMENT`; in `psql` use `\dt+ equipment.*` and `\d+ equipment.alert`.

## Integrity rules enforced by the database

- Every health sample, alert, policy state, threshold alarm and labelled fault must belong to a known asset.
- Health index is 0–100; mode is idle, load or transit; alert status and severity come from fixed lists.
- A resolved alert must name who resolved it.
- A decided approval must name the decider, and the decider cannot be the requester (maker-checker).
- Only one pending approval per model version.
- A document attaches to an asset or an alert and is 1 byte to 10 MB.
- A device key hash must be 64 hexadecimal characters.

## Reporting views

| View | Shows |
|---|---|
| `equipment.v_fleet_status` | Each asset with live mode, health, status band and unresolved alert count |
| `equipment.v_alert_daily` | Alerts per day and asset: count, critical count, grouped windows, suppressed duplicates, latency, lowest health |
| `equipment.v_alarm_load_daily` | Threshold alarms versus fusion alerts per day and asset |
| `equipment.v_health_hourly` | Hourly average and minimum health per asset |

## What is not in PostgreSQL

- Raw telemetry: kept in Kafka for 48 hours and processed in memory. At about 1,360 readings per second, storing it in PostgreSQL would add about 117 million rows a day.
- Model files and uploaded documents: MinIO.
- Users and passwords: the `keycloak` database, managed by Keycloak.

## Server settings

`deploy/docker-compose.yml` starts `postgres:18-alpine` with `shared_buffers=512MB`, `effective_cache_size=1536MB`, `work_mem=16MB`, `max_connections=150`, slow-query logging above 500 ms and SCRAM-SHA-256 passwords. These suit a 12–16 GB server shared with the other containers.

Backup and restore: `scripts/backup.sh`, `scripts/restore.sh` (see the deployment runbook).
