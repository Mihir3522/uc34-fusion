# 03 · Detailed Design (Low-Level Design)

## 1. Repository layout

```
uc34-fusion/
├── docs/                      SDLC documentation (this folder) + evidence/
├── services/                  Java 25 · Spring Boot 4 (Maven multi-module)
│   ├── ingestion-service/     DOM-01
│   └── equipment-api/         DOM-05, DOM-06, assets, audit
├── fusion-engine/             Python 3.13 · FastAPI — DOM-02, DOM-03, DOM-04, health index, baseline
├── simulator/                 Synthetic fleet + live streamer (package `uc34sim`)
├── web/                       React 18 + TypeScript dashboard
├── deploy/                    docker-compose, Keycloak realm, APISIX, Prometheus/Grafana, Helm chart
└── scripts/                   init-secrets, smoke test, load test, demo injection, local end-to-end test
```

## 2. Interfaces

### 2.1 Device ingestion (DOM-01)

`POST /ingest/v1/telemetry` — headers `X-Device-Id`, `X-Api-Key`

```json
{ "assetId": "PMP-07",
  "readings": [ {"sensor": "vibration", "ts": 1766036010020, "value": 2.41},
                {"sensor": "temperature", "ts": 1766036011000, "value": 54.2} ] }
```

| Rule | Behaviour |
|---|---|
| Unknown, disabled or wrong key | 401 |
| Device not bound to `assetId` | 400, counted `uc34_ingest_rejected_total{reason="invalid_batch"}` |
| Sensor not in {vibration, current, pressure, temperature, speed, gps_lat, gps_lon}, non-finite value, \|ts − now\| > 600 s | reading dropped and counted (`invalid_reading`) |
| > 10,000 readings / batch | 400 |
| > 5,000 readings / s / device (Valkey counter) | 429 |
| Accepted | 202 `{accepted, rejected}` → Kafka `telemetry.raw` (key = assetId) |

`POST /ingest/v1/connectors/generic` — inbound connector for systems that send one record per timestamp with many signals (`{assetId, records:[{timestamp: ISO-8601, signals:{speed: 42, gps_lat: 23.01}}]}`); same device authentication and validation.

`POST /ingest/v1/labels` (simulator only) → Kafka `telemetry.labels`. These are ground truth for DOM-06 and are never read by the scoring path.

**MQTT** (optional profile): devices publish to `devices/<deviceId>/telemetry`. Mosquitto authenticates each device, and its ACL allows `pattern write devices/%u/telemetry`. The ingestion service subscribes with its own account and applies the same validation.

Admin (`ADMIN` role): `GET/POST /ingest/v1/admin/devices`, `POST …/{id}/rotate`, `POST …/{id}/disable`. A new key is shown once; only `SHA-256(key)` is stored.

### 2.2 Kafka topics

| Topic | Key | Producer → consumer | Payload |
|---|---|---|---|
| `telemetry.raw` | assetId | ingestion → fusion-engine | `{assetId, deviceId, receivedAt, readings[]}` |
| `fusion.windows` | assetId | fusion-engine → equipment-api | `{assetId, windowEnd, mode, modeConfidence, modeStable, thermallySettled, scoreRatio, anomalous, healthIndex, contributions{sensor:share}, sensors{…}, modelVersion, processedAt}` |
| `baseline.alarms` | assetId | fusion-engine → equipment-api | `{assetId, sensor, ts, value, limit, direction}` |
| `telemetry.labels` | assetId | ingestion → equipment-api | `{assetId, faultType, start, end, severity}` |
| `integration.alert-events` | assetId | equipment-api → other products | Outbound connector, schema `uc34.alert-event.v1`: `{event: alert.opened / alert.acknowledged / alert.resolved, occurredAt, alertId, assetId, status, severity, mode, primaryDriver, hypothesis, explanation, lowestHealth}` |

All topics have 6 partitions. Keying by asset keeps each asset's events in order and on one consumer.

### 2.3 equipment-api (`/api/v1`, Keycloak JWT)

| Method & path | Roles | Purpose |
|---|---|---|
| GET `/assets` | any | Fleet with live mode, HI, score, drivers, status (GOOD ≥ 80, WATCH ≥ 50, CRITICAL, STALE > 30 s) |
| GET `/assets/{id}` · `/assets/{id}/health?minutes=` | any | Detail · HI history (5 s samples) |
| GET `/alerts?status=&assetId=&limit=` · `/alerts/{id}` | any | Alerts with explanation and drivers |
| POST `/alerts/{id}/acknowledge` | OPERATOR, RELIABILITY_ENGINEER, ADMIN | OPEN → ACKNOWLEDGED (audited) |
| POST `/alerts/{id}/resolve` | RELIABILITY_ENGINEER, ADMIN | → RESOLVED (audited) |
| GET `/comparison/summary?hours=` | any | DOM-06 live comparison |
| GET `/audit` | ADMIN | Audit trail |
| GET `/me` | authenticated | Profile: username, name, email, roles, each role's responsibilities and permissions, session expiry |
| GET `/roles` | authenticated | Role matrix (roles, responsibilities, permissions) |
| POST `/me/session/login` · `/me/session/logout` | authenticated | Writes sign-in and sign-out entries to the audit trail |
| GET `/admin/users` · POST `/admin/users` | ADMIN | User management: list users with roles; create a user with roles (temporary password returned once) |
| PUT `/admin/users/{id}/roles` · POST `/admin/users/{id}/enable` · `/disable` · `/reset-password` | ADMIN | Change roles, enable or disable, reset password. The affected user's sessions are ended. An administrator cannot disable themselves or remove their own Administrator role |
| GET `/notifications` | any | Notification Service: one in-app notification per opened alert; also posted to `NOTIFY_WEBHOOK_URL` when set |
| GET `/reports/alerts.csv?hours=` · `/reports/comparison.csv?hours=` | any | Reporting & Export (CSV, formula-injection safe; each export audited) |
| GET `/reports/audit.csv` | ADMIN | Audit trail export |
| GET `/admin/settings` · PUT `/admin/settings/{key}` | ADMIN | Configuration & Feature Flags: alert policy, retention days and three feature flags; validated, audited, applied within 30 s on every replica |
| GET `/admin/jobs` · POST `/admin/jobs/{name}/run` | ADMIN | Scheduler & Background Jobs: `retention-purge` (daily 02:00) and `daily-summary` (daily 08:00); run history; single-run guard by PostgreSQL advisory lock |
| GET `/admin/connectors` | ADMIN | Product & External Connectors: the connectors offered and whether each is on |
| GET `/documents?entityType=&entityId=` · POST `/documents` (multipart) · GET `/documents/{id}/content` · DELETE `/documents/{id}` | any · OPERATOR+ · any · ENGINEER+ | File & Document Management: pdf/png/jpg/txt/csv up to 10 MB attached to an asset or alert; bytes in MinIO bucket `documents`, metadata in PostgreSQL |
| GET `/approvals` | any | Workflow & Approval: activation requests |
| POST `/approvals` | RELIABILITY_ENGINEER, ADMIN | Request activation of a model version (maker) |
| POST `/approvals/{id}/approve` · `/reject` | RELIABILITY_ENGINEER, ADMIN | Decide (checker). The requester cannot decide their own request (409). Approve activates the model in the fusion engine with the approver's token |

### 2.4 fusion-engine (`/ai/v1`, Keycloak JWT)

`GET /stats`, `GET /assets/{id}/latest`, `GET /models`, `GET /models/active`, `POST /models/train` (RELIABILITY_ENGINEER/ADMIN; async job), `GET /models/jobs/{id}`, `POST /models/{v}/activate`, `GET /models/{v}/export` (edge JSON), `GET /evaluation/latest`, `POST /score`. Ops endpoints (not routed by the gateway): `/healthz`, `/metrics`.

**Maker-checker in the engine.** A trained model is never activated automatically, and `POST /models/{v}/activate` returns 409 when the caller is the person who trained that version. The bootstrap model is the only exception.

### 2.4a Sign-in to sign-out

1. The user opens the dashboard. With no valid session, the browser is redirected to the Keycloak sign-in page (authorization code flow with PKCE).
2. The user enters username and password. A user with a temporary password must set a new one (at least 10 characters, not the username). Five failed attempts trigger Keycloak's brute-force lock.
3. Keycloak redirects back with a code; the dashboard exchanges it for tokens kept in session storage. The access token lives 15 minutes and is renewed silently.
4. The dashboard calls `GET /me` for the profile and roles, records one `session.sign-in` audit entry, and shows only the menu items the roles allow. Every API call is checked again on the server.
5. The session ends after 30 minutes idle or 10 hours in total (Keycloak SSO session limits).
6. Sign out records `session.sign-out`, ends the Keycloak session (single sign-out) and returns to the sign-in page.

Users and passwords are stored only in Keycloak. equipment-api manages users through the Keycloak Admin API with its own service account `uc34-admin-svc`, which holds only `manage-users`, `view-users` and `query-users`. Keycloak also keeps its own login event history (30 days).

### 2.5 Dashboard additions

- **My profile** page (account, session, roles and responsibilities, language, link to change password, sign out) and **Users and roles** page (ADMIN).

- **Notifications** page; **Administration** page (ADMIN): editable settings and feature flags, background jobs with *Run now*, connectors, audit trail, devices (rotate key, disable).
- **Help** page: task-based guidance filtered by the user's roles. **Documents** card on the asset page.
- **Models** page: *Request activation* and an approvals table with Approve / Reject.
- **Export CSV** buttons on Alerts, Threshold vs fusion and Administration.
- **Localization:** English, Hindi and Gujarati for navigation, headings, status and actions (`web/src/i18n.ts`). The choice is stored per browser. Alert explanations from the server remain in English.

## 3. Data model (PostgreSQL 18)

Schema `ingestion` (owner `ingestion`): `device(device_id PK, asset_id, key_hash, enabled, created_at, last_seen_at)`.

Schema `equipment` (owner `equipment`):

| Table | Purpose |
|---|---|
| `asset` | Reference data for the 20 demo assets |
| `asset_state` | Latest fused state per asset (1 row/asset, updated every second) |
| `health_sample` | HI history, one sample per asset every 5 s (index asset_id, ts) |
| `alert` | One row per fault episode: status, active, severity, drivers (JSON), explanation, hypothesis, trigger time, latency, occurrences, reopen count, peak ratio, min health, ack/resolve fields, optimistic `version` |
| `alert_policy_state` | Persisted policy memory per asset (k-of-n bit flags, normal run, active, cleared_at, current alert, last sample) |
| `threshold_alarm` | Baseline rising-edge alarms |
| `ground_truth_event` | Injected fault intervals (evaluation only) |
| `audit_log` | Who did what, when |
| `notification` | One row per opened alert, with webhook status |
| `approval_request` | Maker-checker requests: type, subject, status, requester, decider |
| `app_setting` | Runtime settings and feature flags that override deployment defaults |
| `job_run` | History of background job runs |
| `document` | Metadata of files attached to assets and alerts |

Flyway owns the schema (migrations V1–V6 for equipment, V1–V2 for ingestion). Each service has its own database login, limited to its own schema.

Migration V5 adds integrity in the database itself: foreign keys to `asset`, value checks (health 0–100, fixed status and severity lists, a resolved alert names its resolver, an approval's decider differs from its requester), one pending approval per model, query indexes, four reporting views, a read-only role `uc34_readonly`, and comments on every table. `database/` holds a standalone installer, a one-file schema reference, sample data and a self-check; see `database/README.md`.

## 4. Algorithms

### 4.1 Alignment & windowing (DOM-02, FR-002) — `fusion-engine/app/core/windowing.py`

1. **Bucketing (resampling).** Every sample with event time *ts* ∈ (t−1, t] goes to bucket *t*. Per bucket and sensor:
   - vibration: RMS and kurtosis (from raw moments)
   - current and pressure: mean and standard deviation
   - temperature and speed: mean
2. **Windows.** A window ends every second (step 1 s) and covers 10 s. Each window feature is the **median** of its 10 bucket values. The median makes it robust to single-sample glitches, 3 s motor inrush and road bumps.
3. **Watermark.** Bucket *t* closes when the asset's max event time − 1.0 s (allowed lateness) ≥ *t*. Later samples are dropped and counted (`fusion_late_readings_total`).
4. **No leakage.**
   - A window ending at *t* only uses samples with event time ≤ *t* (tested: `test_no_future_leakage`, `test_late_samples_are_dropped_not_backfilled`).
   - Training uses hours 0–4 with no faults; evaluation uses hours 4–28 with a different seed.
   - Batch and streaming share one function (tested: `test_streaming_matches_batch`).

### 4.2 Operating-mode detection (DOM-03, FR-003) — `models.py::ModeDetector`

Random Forest (60 trees, depth 10) on `[speed, log1p(current), pressure, log(vib_rms), log(cur_std)]`, trained on labelled simulated windows. The label is the physical state:
- transit: speed ≥ 2 km/h
- load: pump running
- idle: otherwise

**Transition guard:** a window is only scored when the predicted mode has been the same for the last 11 windows.

### 4.3 Multivariate anomaly model and explanation (DOM-04, FR-004/005) — `models.py::AnomalyEngine`

- **Features (7):** log vib_rms, log vib_kurt, cur_mean, log cur_std, pres_mean, log pres_std, temperature.
- **Models.** For each asset × mode there are two Gaussian models:
  - *Settled:* all 7 features. Used once the asset has been in the same mode for ≥ 600 windows (10 min ≈ 3 thermal time constants).
  - *Warm-up:* 6 features, without temperature. Used before that.

  Without the warm-up split, warm-up temperature swings (≈ 20 °C) made the model blind to an 8 °C bearing temperature rise.
- **Fitting.**
  - Ledoit-Wolf shrinkage covariance, plus a **sensor noise floor** on the diagonal (0.05 bar, 0.3 A, 0.5 °C …). Without the floor, near-constant signals such as pressure with the pump off cause false alarms.
  - Score: d² = (x−μ)ᵀP(x−μ).
  - Threshold = 99.9th percentile of training d² × **margin 3.0**.
  - Fleet-level per-mode models are the fallback when an asset has too little data in a mode.
- **Contributions.** cᵢ = (x−μ)ᵢ·(P(x−μ))ᵢ, so Σcᵢ = d² exactly. Negative terms are clipped, terms are grouped by sensor, and the result is normalised to 100 %. The explanation therefore comes from the same quantity that triggered the alert.
- **Explanation text** (Java `ExplanationBuilder`):
  - It lists the top drivers (each ≥ 15 % share).
  - It adds a hypothesis from the driver pattern: vibration + temperature → bearing wear; pressure + vibration → cavitation; current + temperature → motor overload.
  - Drivers are smoothed over the episode: a running mean for the first 10 windows, then an EWMA (α = 0.1).

**Tuning record (hold-out, 20 assets × 24 h):**

| Variant | Margin | F1 | FA/asset/day | Mean delay |
|---|---|---|---|---|
| Single model, no noise floor | 1.5 | 0.82 | 2.4 | 86 s |
| Single model, no noise floor | 2.0 | 0.90 | 1.2 | 105 s |
| Warm-up split, no floor | 2.0 | 0.73 | 4.1 | 43 s |
| Warm-up split + noise floor | 2.0 | 0.82 | 2.4 | 71 s |
| **Warm-up split + noise floor (chosen)** | **3.0** | **0.91** | **1.05** | **97 s** |

Benchmarked alternatives (ADR-03): PyOD's Isolation Forest and ECOD, run by `scripts/benchmark_pyod.py` on the same data, features and alert policy. They reached F1 0.30 and 0.62 against 0.91, and give no exact per-sensor decomposition (results in 06 §2.2).

**Tuning caveat.** The margin and the warm-up design were chosen by looking at the 24 h hold-out set (seed 2), so that figure is optimistic. A confirmation set (seed 3, hours 28–52) that was never used for tuning gives F1 0.93 and 0.9 false alarms per asset per day.

### 4.4 Health index (DOM-05) — `models.py::health_from_ratio`

HI_raw = 100 / (1 + (r/1.5)³), with r = d² / threshold. Then HI = EWMA(HI_raw, α = 0.15). This gives:
- r ≤ 0.5 → ≈ 96–100
- r = 1 → 77
- r = 1.5 → 50
- r = 3 → 11

Bands: GOOD ≥ 80, WATCH 50–80, CRITICAL < 50.

### 4.5 Alert policy: persistence, grouping, suppression (DOM-05, FR-007)

Implemented in `AlertPolicy.java`, mirrored in `policy.py`; both pass the same scenarios.

| Step | Rule | Default |
|---|---|---|
| Persistence | Open when ≥ K of the last N windows are anomalous | K = 3, N = 5 |
| Grouping | While active, anomalous windows only UPDATE the alert (occurrences++, drivers smoothed, peak/min-HI tracked) | — |
| Clear | Inactive after CLEAR consecutive normal windows | 120 s |
| Suppression | A new episode within COOLDOWN of the clear re-opens the same alert (counted, no new alarm) | 600 s |
| Severity | From min HI: < 30 CRITICAL, < 60 MAJOR, else MINOR | — |
| Latency | `created_at − trigger_window_end` (NFR-01) | ≤ 5 s |

Concurrency: the per-asset policy row is read with `SELECT … FOR UPDATE`, and `alert` has an optimistic `@Version`.

### 4.6 Comparison analytics (DOM-06, FR-008) — `ComparisonCalculator.java`, `pipeline.evaluate`

- **Threshold baseline (today's method).** Fixed per-sensor HIGH limits, with no mode awareness, applied to 1 s values:
  - vibration > 4.5 mm/s (ISO 10816 zone C)
  - current > 1.15 × rated
  - pressure > 1.25 × nominal
  - bearing temperature > steady load temperature + 6 °C

  Each rising edge is one alarm.
- **Tuned baseline** (reference only): the same limits with a 5 s debounce and 60 s re-arm.
- **Matching.** An alarm or alert is a true positive if its trigger time is in [fault start, fault end + 120 s] on the same asset. A fault counts as detected if any trigger falls in that interval.
  - Precision = TP / all alarms; recall = detected / faults.
  - False alarms per asset per day = FP / (assets × days).
  - Detection delay = first trigger − fault start.
