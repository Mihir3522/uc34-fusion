# 01 · Software Requirements Specification (SRS)

## 1. Purpose and context

Today each sensor has its own fixed threshold, and operators correlate the alarms by hand. That misses faults that only show up across several signals (for example, slightly higher vibration together with slightly higher bearing temperature). It also floods operators with nuisance alarms during normal transients: motor inrush, pressure surges, road bumps.

This system fuses the streams per asset and per operating mode. Operators get one explained alert instead of many raw alarms, and each asset gets a health index.

## 2. Stakeholders and users

| User | Needs | Primary screens |
|---|---|---|
| Equipment Operator | Know which asset needs attention now and why. Acknowledge alerts. | Fleet overview, Alerts |
| Reliability Engineer | Investigate drivers and trends. Resolve alerts. Check model quality. | Asset detail, Alerts, Comparison, Models |
| Fleet / Plant Manager | Fleet health at a glance. Proof that alarm noise went down. | Fleet overview, Comparison |
| Administrator | Manage devices and users. Audit. | Admin (API), Keycloak console |

## 3. Data

No live client data (rule 5). The data sources are:
- **Simulated fleet:** 20 assets (10 industrial pump skids `PMP-01…10`, 10 truck-mounted mobile pump units `MOB-01…10`). Each asset streams:

| Sensor | Signal | Rate | Unit |
|---|---|---|---|
| Accelerometer | vibration | 50 Hz | mm/s |
| Motor current (CT) | current | 10 Hz | A |
| Discharge pressure | pressure | 5 Hz | bar |
| Bearing temperature (RTD) | temperature | 1 Hz | °C |
| CAN bus | speed | 1 Hz | km/h |
| GPS | lat/lon | 1 Hz | deg |

  That is 6 sensor types at 5 different rates, about 1,360 messages/s for the fleet.
- **Injected, labelled anomalies:**
  - bearing wear: vibration ↑ plus temperature ↑, correlated and slow
  - cavitation: pressure ↓ plus pressure ripple ↑ plus vibration ↑
  - motor overload: current ↑ plus temperature ↑

  Labels go to a separate topic and are used only for evaluation.
- **Realistic nuisance transients** that trip fixed thresholds but are normal: motor start inrush, pressure surge on stop, road bumps in transit, single-sample sensor glitches.
- **Planned extension:** a loader for the SKAB public pump dataset, for external benchmarking.

## 4. Functional requirements

| ID | The solution must | Done when (acceptance) | Module |
|---|---|---|---|
| FR-001 | Ingest multi-rate sensor streams | ≥ 1,000 messages/s ingested; devices authenticated; invalid messages rejected and counted | DOM-01 |
| FR-002 | Resample and align into windows | Aligned windows without leakage: a window ending at *t* uses only samples with event time ≤ *t*; scalers and models are fitted on training time ranges only | DOM-02 |
| FR-003 | Detect operating mode (idle, load, transit) | Mode accuracy ≥ 90 % on labelled data (hold-out) | DOM-03 |
| FR-004 | Score multivariate anomalies per mode | F1 ≥ 0.7 on injected anomalies (event-level, hold-out) | DOM-04 |
| FR-005 | Identify signals driving each anomaly | Every alert carries ranked sensor contributions (sum to 100 %) and a text explanation | DOM-04/05 |
| FR-006 | Compute a 0–100 health index per asset | Every demo asset has a live HI; HI drops during injected faults | DOM-05 |
| FR-007 | Group and suppress duplicate alerts | One open alert per asset per fault episode; repeats increment a counter; cooldown suppression is counted | DOM-05 |
| FR-008 | Compare the threshold baseline with fusion | Dashboard and API show false alarms per asset per day, precision/recall/F1 and detection lead time for both methods | DOM-06 |
| FR-009 | Alert lifecycle | Operator can acknowledge; engineer can resolve; every action is audited | DOM-05 |
| FR-011 | Role creation | An administrator creates, edits and deletes custom roles made of permissions from a fixed catalogue and gives them to users; the permissions take effect on the server within 10 s; every change is audited | Access management |
| FR-012 | Reports with export | Seven reports run on screen with period, asset, severity and status filters; each exports as CSV exactly as filtered and can be printed; exports are audited and can be switched off | Reporting & Export |
| FR-013 | List filters | Fleet, alerts, notifications, users, devices and audit trail can be narrowed by text and by their main attributes | Dashboard |
| FR-014 | Self-service password reset | The sign-in page offers Forgot password; a single-use link valid for 5 minutes is emailed; the page carries the product logo | Identity |
| FR-015 | Themes | Light and dark themes, switchable, remembered per browser; chart colours validated for both | Dashboard |
| FR-010 | Model management | Train/re-train via API; versioned bundle stored in MinIO; the active version is visible | Model registry |

## 5. Non-functional requirements

| ID | Category | Requirement | Target |
|---|---|---|---|
| NFR-01 | Latency | Time from the last reading of the triggering window to the alert being available on the API | ≤ 5 s (p95) |
| NFR-02 | Throughput | Sustained ingestion | ≥ 1,000 msg/s, headroom to 5,000 |
| NFR-03 | Security | Sign-in for every user access (OIDC/Keycloak), server-side role checks, device API keys stored hashed, no secrets in code, clean SonarQube/Trivy | Mandatory (rule 7) |
| NFR-04 | Standalone | No dependency on Amnex product code; integration only through documented REST APIs and Kafka topics | Mandatory (rule 1) |
| NFR-05 | Stack | Java 25 + Spring Boot 4, React + TypeScript, PostgreSQL 18, Python 3.13 + FastAPI only for AI | Mandatory (rule 4) |
| NFR-06 | Observability | Prometheus metrics on every service; Grafana dashboard | — |
| NFR-07 | Portability | Docker Compose and Helm; configuration through environment variables | — |
| NFR-08 | Explainability | Contributions are computed from the same model that scores (not post hoc) | — |
| NFR-09 | Reproducibility | Simulator and training are deterministic for a seed | — |
| NFR-10 | Auditability | All user actions on alerts, devices and models are written to the audit log | — |

## 6. Success metrics (from the brief)

| Metric | Target | Baseline | How measured |
|---|---|---|---|
| False alarms per asset per day | ≥ 50 % reduction | Threshold baseline (measured on the same data) | Evaluation harness + DOM-06 live counters |
| Anomaly detection F1 | ≥ 0.7 | Threshold baseline | Event-level F1 on injected anomalies |
| Alert latency | ≤ 5 s | n/a | `alert.created_at − trigger_window_end` |
| Assets with health index | All demo assets (20) | 0 | `/api/v1/assets` |

## 7. User stories

- **US-1 (Operator):** As an operator, I see all 20 assets with a coloured health index, so I know where to look first.
- **US-2 (Operator):** As an operator, I get **one** alert per fault episode that names the driving sensors, so I am not flooded.
- **US-3 (Operator):** As an operator, I can acknowledge an alert, so my team knows it is being handled.
- **US-4 (Engineer):** As a reliability engineer, I can open an asset and see the health trend, mode timeline and anomaly score, so I can diagnose the fault.
- **US-5 (Engineer):** As a reliability engineer, I can resolve an alert with a note.
- **US-6 (Manager):** As a plant manager, I can see threshold vs fusion false alarms and F1, so I can judge the value.
- **US-7 (Engineer):** As a reliability engineer, I can retrain the model and see which version is active.

## 8. Constraints and assumptions

- A1: Asset clocks are NTP-synchronised to within 1 s; late data up to 2 s is accepted (watermark).
- A2: The first 2 simulated hours per asset are fault-free and used for training. Evaluation uses later, unseen hours.
- A3: The modes are idle (powered, pump off, stationary), load (pump running, stationary) and transit (vehicle moving, pump off). Industrial skids never enter transit.
- A4: Ground-truth labels are never visible to the scoring path.

## 9. Traceability matrix

| Req | Design | Code | Test |
|---|---|---|---|
| FR-001 | 02 §3, 03 §2 | `services/ingestion-service` | `IngestionLoadTest` (scripts/load_test.py), `DeviceKeyServiceTest` |
| FR-002 | 03 §4.1 | `fusion-engine/app/core/windowing.py` | `test_windowing.py::test_no_future_leakage` |
| FR-003 | 03 §4.2 | `fusion-engine/app/core/mode.py` | `test_models.py::test_mode_accuracy`, eval report |
| FR-004 | 03 §4.3 | `fusion-engine/app/core/anomaly.py` | `test_models.py::test_f1_target`, eval report |
| FR-005 | 03 §4.3 | `anomaly.py::contributions` | `test_models.py::test_contributions_sum` |
| FR-006 | 03 §4.4 | `fusion-engine/app/core/health.py`, `equipment-api` HealthService | `test_health.py` |
| FR-007 | 03 §4.5 | `equipment-api/.../alert/AlertPolicy.java` | `AlertPolicyTest`, `test_alert_policy.py` |
| FR-008 | 03 §4.6 | `ComparisonService.java`, `evaluation.py` | `ComparisonServiceTest`, eval report |
| FR-009 | 03 §3 | `AlertController.java` | `AlertPolicyTest`, API smoke test |
| FR-010 | 03 §3.3 | `fusion-engine/app/api/models.py` | API smoke test |
| NFR-01 | 03 §4.5 | alert engine | `scripts/smoke_test.sh` latency check |
| NFR-03 | 04 | Security configs | SonarQube/Trivy in CI |
