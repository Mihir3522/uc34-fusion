# 05 · Test Plan

## 1. Strategy

| Level | Scope | Tooling | Run by |
|---|---|---|---|
| Unit | Windowing, mode, anomaly, contributions, health, alert policy, baseline, device keys, validator, comparison maths, explanation | pytest; JUnit 5 + AssertJ | CI on every push |
| Model acceptance | FR-003/004/005 thresholds on a hold-out set | pytest (`test_models.py`), evaluation harness | CI + release |
| Consistency | Streaming path == batch path (no train/serve skew); Java policy == Python policy | `test_streaming.py`, same scenarios in `AlertPolicyTest` / `test_policy.py` | CI |
| API | Auth required (401), roles (403), model endpoints, scoring | FastAPI TestClient; Spring (server) | CI |
| Integration (local) | Live simulator → HTTP ingestion stand-in (same key check) → streaming engine → alert policy, real time | `scripts/e2e_local.py` | Release |
| System / smoke | Deployed stack: sign-in, 401, 20 assets with HI, model active, injected fault → explained alert, latency ≤ 5 s | `scripts/smoke_test.sh` | After every deploy |
| Performance | ≥ 1,000 msg/s through the gateway | `scripts/load_test.py`, Grafana | Release |
| Security | Secrets, SAST, dependency and image vulnerabilities | gitleaks, SonarQube, Trivy, pip-audit, npm audit | CI |
| UI | Pages render, no console errors, role-gated buttons | Playwright screenshots (mock data) | Release |

## 2. Acceptance criteria → tests

| Req | Criterion | Test |
|---|---|---|
| FR-001 | ≥ 1,000 msg/s; auth; invalid rejected | `e2e_local.py` (readings/s), `load_test.py`, `DeviceKeysTest`, `TelemetryValidatorTest`, smoke 401 |
| FR-002 | Aligned windows without leakage | `test_no_future_leakage`, `test_bucket_boundaries_are_right_closed`, `test_late_samples_are_dropped_not_backfilled`, `test_streaming_matches_batch` |
| FR-003 | Mode accuracy ≥ 90 % | `test_mode_accuracy`, evaluation report |
| FR-004 | F1 ≥ 0.7 | `test_f1_target`, evaluation report |
| FR-005 | Explanation for every alert | `test_every_alert_has_explanation`, `test_contributions_decompose_score`, `ExplanationBuilderTest` |
| FR-006 | HI for all assets, drops in faults | `test_health_index_shape`, `test_bearing_fault_names_vibration_and_temperature` (HI < 30), e2e |
| FR-007 | Grouping / suppression | `AlertPolicyTest`, `test_policy.py` |
| FR-008 | Comparison | `ComparisonCalculatorTest`, evaluation report |
| NFR-01 | Alert latency ≤ 5 s | e2e (`alertLatencyS`), smoke test, Grafana p95 |

## 3. Test data

The simulator is deterministic per seed:
- **Training:** hours 0–4, seed 1, no faults.
- **Hold-out:** hours 4–28, seed 2. It contains 109 injected faults: 40 bearing wear, 37 cavitation, 32 motor overload.
- **Nuisance transients** (inrush, surge, bumps, glitches) are present in both sets.

## 4. Entry / exit

- **Entry:** code builds; unit tests green.
- **Exit:**
  - All acceptance tests pass.
  - KPIs meet their targets in the evaluation and e2e runs.
  - No HIGH/CRITICAL findings without a waiver.
  - Smoke test passes on the server.
