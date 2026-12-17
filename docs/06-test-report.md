# 06 · Test Report

Build under test: commit of 17 Dec 2026 · model config: warm-up-aware Gaussian, margin 3.0 · alert policy K=3/N=5, clear 120 s, cooldown 600 s.

## 1. Summary

| KPI (brief §06) | Target | Result | Status |
|---|---|---|---|
| False alarms / asset / day | ≥ 50 % reduction vs threshold | 424.6 → **1.05** (**−99.8 %**) | ✅ |
| Anomaly detection F1 | ≥ 0.7 | **0.91** (baseline 0.35) | ✅ |
| Alert latency | ≤ 5 s | **1.14 s** max (real-time e2e) | ✅ |
| Assets with health index | all demo assets | **20 / 20** | ✅ |
| FR-001 ingestion | ≥ 1,000 msg/s | **1,379 msg/s** sustained for 22 min (live fleet, 0 rejected, 0 late) | ✅ (Java path: re-measure on server, §5) |
| FR-002 leakage-free windows | — | 4 unit tests pass; streaming == batch | ✅ |
| FR-003 mode accuracy | ≥ 90 % | **99.3 %** | ✅ |
| FR-004 F1 | ≥ 0.7 | **0.91** event-level · 0.84 window-level | ✅ |
| FR-005 explanation for every alert | 100 % | 100 % (tested) | ✅ |

## 2. Offline hold-out evaluation (`docs/evidence/evaluation_report.json`)

20 assets, trained on 4 h of fault-free history (seed 1) and evaluated on the **next 24 h** (seed 2). The evaluation set contains 109 injected faults and all normal nuisance transients.

| Method | Alarms | False alarms | FA/asset/day | Precision | Recall | F1 | Mean delay |
|---|---|---|---|---|---|---|---|
| Threshold baseline (today) | 11,230 | 8,492 | 424.6 | 0.24 | 0.63 | 0.35 | 172 s |
| Tuned thresholds (5 s debounce, 60 s re-arm) | 26 | 0 | 0.0 | 1.00 | 0.22 | 0.36 | 451 s |
| **Multisensor fusion** | **129** | **21** | **1.05** | **0.84** | **0.99** | **0.91** | **97 s** |

| Fault type | Threshold | Tuned | Fusion |
|---|---|---|---|
| Bearing wear | 40/40 | 19/40 | **40/40** |
| Cavitation | 10/37 | 0/37 | **37/37** |
| Motor overload | 19/32 | 5/32 | **31/32** |

**Reading the result.**
- Fusion cuts false alarms by 99.8 % and still catches 108 of 109 faults, on average 75 s earlier.
- Tuning thresholds removes the false alarms only by missing 78 % of faults.
- Cavitation (a pressure drop combined with more vibration) is invisible to per-sensor HIGH limits.
- The median lowest health index during a fault is 2.4.

### 2.1 Confirmation on data never used for tuning (`docs/evidence/evaluation_confirmation_seed3.json`)

The margin and the warm-up design were tuned while looking at the hold-out set above, so its figures are optimistic. A second 24 h set (seed 3, hours 28–52, 117 faults) was generated afterwards and evaluated once.

| Method | False alarms | FA/asset/day | Precision | Recall | F1 | Mean delay |
|---|---|---|---|---|---|---|
| Threshold baseline | 8,730 | 436.5 | 0.23 | 0.62 | 0.33 | 228 s |
| **Multisensor fusion** | **18** | **0.90** | **0.86** | **1.00** | **0.93** | **108 s** |

False-alarm reduction 99.8 %; mode accuracy 99.3 %; all 117 faults detected.

### 2.2 Benchmark against PyOD detectors (`docs/evidence/pyod_benchmark.json`)

Same data, features, mode detector, transition guard and alert policy (`scripts/benchmark_pyod.py`). The PyOD detectors use the 99.9th percentile of their own training scores as threshold and were not tuned further.

| Detector | F1 | Precision | Recall | FA/asset/day | Window ROC-AUC | Window average precision |
|---|---|---|---|---|---|---|
| **Per-asset, per-mode Gaussian (this system)** | **0.91** | 0.84 | 0.99 | 1.05 | 0.987 | 0.89 |
| PyOD ECOD | 0.62 | 0.54 | 0.72 | 3.30 | 0.940 | 0.55 |
| PyOD Isolation Forest | 0.30 | 0.20 | 0.53 | 10.30 | 0.914 | 0.46 |

## 3. Real-time end-to-end test (`docs/evidence/e2e_local.json`)

**Setup.** The live simulator (20 assets, wall-clock time) posts HTTP batches to an ingestion stand-in. The stand-in uses the same device-key check as `ingestion-service`. Batches feed the streaming fusion engine and then the alert policy. The run lasted 1,320 s; a bearing fault was injected on PMP-07 at t = 700 s, after it had been running in load for more than 10 min.

| Measure | Result |
|---|---|
| Throughput | 1,379 readings/s, 26,386 batches, 0 rejected, 0 late-dropped |
| Window emit delay (watermark 1 s + processing) | p50 1.14 s · p95 1.21 s · max 1.29 s |
| Engine processing per window | ≈ 6.6 ms (2-vCPU workspace, simulator on the same host) |
| Fusion alerts (whole fleet, 22 min) | **1** (the injected fault); **0 false alerts** |
| Threshold baseline alarms (same period) | 162 |
| Detection delay from fault start | 61 s |
| Alert latency (window end → alert) | 1.14 s |
| PMP-07 drivers at alert → at end of episode | vibration 98 % → **temperature 86 %, vibration 13 %** (bearing-wear signature) |
| PMP-07 health index | 100 before → 0.2 minimum during fault |

An earlier 10-minute run (`e2e_local_10min_unsettled.json`) restarted the engine shortly before the fault. The alert was correct, but it named only vibration, because temperature is scored only after 10 minutes in mode. This is why the demo script requires the stack to run for at least 15 minutes first.

## 4. Automated tests

| Suite | Result |
|---|---|
| fusion-engine pytest (windowing, models, policy, streaming == batch, API/auth, maker-checker) | **25 passed** |
| ruff lint + security rules (S) on fusion-engine | clean |
| Java unit tests: AlertPolicy, ExplanationBuilder, ComparisonCalculator, Csv, ApprovalRules, SettingRules, DocumentRules, UserRules, GenericConnectorMapper, DeviceKeys, TelemetryValidator | **34 passed** (compiled with JDK 21 against a JUnit stand-in; see §5) |
| Java unit tests added for custom roles and reports: Permissions (6), ReportCatalogue (3) plus the existing UserRules and Csv | **16 passed** in this run (9 of them new); 43 Java logic tests in total |
| Java syntax parse (tree-sitter) of all 106 Java files | 0 errors |
| Report SQL: all seven reports run on PostgreSQL 18.7 with and without the asset filter; returned columns match the declared columns | OK |
| Migration V6 (custom roles) on PostgreSQL 18.7 and 16.15; `verify.sql` now checks 11 integrity rules | OK |
| Keycloak 26.4.7 (run locally from the official distribution): realm file imports; sign-in theme renders in light and dark; Forgot Password sends the email and the link opens the new-password page; `keycloak-apply.sh` settings applied to a realm imported from the previous file; every Admin API call used by the Users page succeeds with the restricted service account | OK |
| UI render check in both themes (Playwright, mock data): fleet, alerts, reports, users with custom roles, administration, comparison, asset, notifications, profile | Rendered, no app console errors |
| Database on **PostgreSQL 18.7**: `database/install.sh`, `verify.sql` (8 integrity rules refuse bad data), deployment init script, server settings, the application's typical writes, read-only role | OK |
| Same scripts on PostgreSQL 16.15 | OK |
| React: `tsc -b` strict + `vite build` | OK |
| UI render check (Playwright, mock data): fleet, alerts, asset, comparison, models, notifications, administration (setting save, run job), help, documents, profile, users (create, change role), language switch | Rendered, no app console errors |
| `docker compose config` | valid (16 services) |
| Key derivation Java ↔ Python | identical (test vector) |

## 5. Open items: must run on the server (19 Dec)

These steps need Maven Central and Docker, which the build workspace did not have. Fill in each result before the jury.

| # | Check | Command | Result |
|---|---|---|---|
| 1 | Java full build + JUnit (Spring Boot 4, JDK 25) | `cd services && mvn -B verify` | ☑ 17 Dec, Codespace: both service images built (version before I-5). ☐ Rebuild with the I-5 changes |
| 2 | Stack up + healthy | `docker compose … up -d --build && docker compose … ps` | ☑ 17 Dec, Codespace: all containers up; Java services and fusion-engine healthy. ☐ Repeat on the jury server |
| 3 | Smoke test (sign-in, 401, 20 HI, explained alert, latency ≤ 5 s) | `./scripts/smoke_test.sh` | ◐ 17 Dec, Codespace, without fault injection: 6 of 6 PASS (20/20 health index, 1,370 readings/s). ☐ Full run with injected fault; ☐ new checks for reports and custom roles |
| 4 | Gateway → Java ingestion ≥ 1,000 msg/s | `scripts/load_test.py --rate 3000` | ☐ |
| 5 | Trivy fs + image, gitleaks, SonarQube gate | CI pipeline | ☐ |
| 6 | Common modules on the live stack: change a setting, run both jobs, upload and download a document, export CSV, approve a model as a second user, post to `/ingest/v1/connectors/generic`, read `integration.alert-events` | Dashboard + `docker compose exec kafka …` | ☐ |
| 6a | Access journey on the live stack: sign in, forced password change for a new user, profile, create user, change roles, disable, sign out; confirm the audit entries | Dashboard as `admin` and as the new user | ☐ |
| 6b | I-5 features on the live stack: create a custom role, give it to `manager`, confirm Resolve appears for that user; run each report and export CSV; Forgot Password email arrives in the demo inbox; theme switch | Dashboard + `http://127.0.0.1:8025` | ☐ |
| 7 | Backup then restore on a scratch copy | `bash scripts/backup.sh` · `bash scripts/restore.sh backups/<stamp>` | ☐ |

## 6. Known limitations

- The data is synthetic (rule 5). The SKAB public dataset named in the brief has not been used; a loader is a planned extension.
- Stream processing uses a plain Python Kafka consumer, not Faust, Bytewax or Flink (ADR-09). The anomaly model is not PyOD or an LSTM autoencoder (ADR-03; PyOD is benchmarked in §2.2).
- Vault is not deployed; secrets come from a generated environment file.
- None of the Spring code, the MinIO document store, the scheduled jobs or the backup scripts has run yet; §5 lists the checks.
- Single-node Kafka and PostgreSQL in Compose. Production HA is designed in the Helm chart, with the platform services as dependencies.
- Edge deployment is designed (portable JSON model export) but not built in this sprint.
