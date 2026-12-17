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
| fusion-engine pytest (windowing, models, policy, streaming == batch, API/auth) | **24 passed** |
| ruff lint + security rules (S) on fusion-engine | clean |
| Java unit tests: AlertPolicy, ExplanationBuilder, ComparisonCalculator, DeviceKeys, TelemetryValidator | **16 passed** (compiled with JDK 21 against a JUnit stand-in; see §5) |
| Java syntax parse (tree-sitter) of all 58 Java files | 0 errors |
| SQL migrations applied to PostgreSQL | OK (20 assets seeded) |
| React: `tsc -b` strict + `vite build` | OK |
| UI render check (Playwright, mock data): fleet, alerts, asset, comparison, models | Rendered, no app console errors |
| `docker compose config` | valid (14 images) |
| Key derivation Java ↔ Python | identical (test vector) |

## 5. Open items: must run on the server (19 Dec)

These steps need Maven Central and Docker, which the build workspace did not have. Fill in each result before the jury.

| # | Check | Command | Result |
|---|---|---|---|
| 1 | Java full build + JUnit (Spring Boot 4, JDK 25) | `cd services && mvn -B verify` | ☐ |
| 2 | Stack up + healthy | `docker compose … up -d --build && docker compose … ps` | ☐ |
| 3 | Smoke test (sign-in, 401, 20 HI, explained alert, latency ≤ 5 s) | `./scripts/smoke_test.sh` | ☐ |
| 4 | Gateway → Java ingestion ≥ 1,000 msg/s | `scripts/load_test.py --rate 3000` | ☐ |
| 5 | Trivy fs + image, gitleaks, SonarQube gate | CI pipeline | ☐ |

## 6. Known limitations

- The data is synthetic (rule 5). The SKAB public dataset loader is a planned extension for external validation.
- Single-node Kafka and PostgreSQL in Compose. Production HA is designed in the Helm chart, with the platform services as dependencies.
- Edge deployment is designed (portable JSON model export) but not built in this sprint.
