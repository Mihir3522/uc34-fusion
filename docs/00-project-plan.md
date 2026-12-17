# 00 · Project Plan

| Item | Value |
|---|---|
| Problem statement | SARJAN-2027-T07-UC34 — Multisensor Fusion & Equipment Intelligence |
| Business units | Industrial / Mobility |
| Aligned products | Samarth, Trackous, Eargo |
| Type · complexity | Common Accelerator · High |
| Build sprint | 17–19 Dec 2026 |
| Deploy deadline | **19 Dec 2026, 23:00 IST** (internal target: 19 Dec, 18:00 IST) |
| Jury (top 10) | 23–24 Dec 2026, 15:00–19:00 |

## 1. Goal

Replace per-sensor fixed thresholds and manual correlation with a fusion engine that:

1. ingests sensor streams that arrive at different rates,
2. aligns them into leakage-free feature windows,
3. recognises the operating mode (idle, load, transit),
4. learns normal multivariate behaviour **per asset and per mode**,
5. computes a 0–100 health index,
6. raises **explained** alerts in near real time, grouped and de-duplicated,
7. proves its value against the threshold baseline: ≥ 50 % fewer false alarms and F1 ≥ 0.7.

## 2. Development method

We use a **time-boxed iterative SDLC (Scrum-style mini-sprints)**. The sprint is 2.5 days, so we run four iterations. Each iteration is planned, designed, built, tested and reviewed. Documentation is produced at every stage, as the rules require.

| Iteration | Window (IST) | Phase focus | Exit criteria |
|---|---|---|---|
| I-0 Inception | 17 Dec 11:00–13:00 | Requirement analysis, plan, SRS, risk log | SRS + traceability baseline approved |
| I-1 Design | 17 Dec 13:00–16:00 | Architecture (HLD), data model, API/topic contracts, algorithms (LLD) | Design docs reviewed; contracts frozen |
| I-2 Core build | 17 Dec 16:00 → 18 Dec 18:00 | Simulator, fusion engine, Java services, UI, platform | All 6 DOM modules run end to end on the dev stack |
| I-3 Hardening | 18 Dec 18:00 → 19 Dec 14:00 | Testing, KPI measurement, security scans, docs | Test report green; KPIs measured; scans clean |
| I-4 Release | 19 Dec 14:00–18:00 | Deploy to server, smoke test, demo rehearsal | Live on server ≥ 5 h before cut-off |

**Definition of Done (every work item):** code reviewed, unit tests pass, no secrets in code, documented in the matching `docs/` file, traceable to an FR/NFR.

## 3. Scope

**Must build (in scope)**
- Stream ingestion of ≥ 4 sensor types at different rates (DOM-01)
- Time alignment and feature windows (DOM-02)
- Operating mode detection (DOM-03)
- Multivariate anomaly detection per asset (DOM-04)
- Health index and explained alerts (DOM-05)
- Comparison with threshold baseline (DOM-06)

**If time permits — selected:** alarm deduplication and grouping (built into DOM-05).
**If time permits — deferred:** edge deployment of the model. The design is documented in `02-architecture.md §8`; the model bundle is already portable (a NumPy-only scorer).
**Not in scope:** control actions; live client telemetry.

**Common platform modules.** The brief lists 35 common modules. In this sprint we implement the parts the use case needs, using the mandated platform components:
- Identity & Access, and Roles & Permissions: Keycloak
- API Gateway: APISIX
- Event Streaming: Kafka
- Data Ingestion: DOM-01
- Model Registry & Serving: MinIO plus the fusion-engine API
- AI Evaluation & Benchmarking: the evaluation harness
- Audit Trail
- Dashboard & Visualisation
- Observability: Prometheus and Grafana
- Security Services: Vault-ready secrets, scans
- CI/CD: GitLab CI
- Deployment & Infrastructure: Compose and Helm
- Test Automation

The remaining common modules come from the shared package after jury selection (see `02-architecture.md §9`).

## 4. Roles (RACI for a solo / small team)

| Role | Responsibility |
|---|---|
| Product owner | Requirements, acceptance against "Done when" criteria |
| Architect / developer | Design, Java services, fusion engine, UI |
| QA | Test plan, automated tests, KPI measurement |
| DevSecOps | Pipelines, scans, deployment, runbook |

*(The team should fill in names. One person may hold several roles.)*

## 5. Work breakdown

| WBS | Work package | Module / FR | Iteration |
|---|---|---|---|
| 1 | Sensor simulator with injected, labelled anomalies (20 assets, 5 sensor types) | Data | I-2 |
| 2 | Ingestion service: HTTP batch + MQTT, device authentication, Kafka producer | DOM-01 / FR-001 | I-2 |
| 3 | Alignment & windowing (multi-rate resampling, watermarking) | DOM-02 / FR-002 | I-2 |
| 4 | Operating mode classifier | DOM-03 / FR-003 | I-2 |
| 5 | Mode-specific multivariate anomaly models + contributions | DOM-04 / FR-004, FR-005 | I-2 |
| 6 | Health index, alert engine (persistence, grouping, suppression) | DOM-05 | I-2 |
| 7 | Threshold baseline + comparison analytics | DOM-06 | I-2 |
| 8 | React dashboard (fleet, asset, alerts, comparison) | UI | I-2 |
| 9 | Keycloak, APISIX, Kafka, Valkey, MinIO, PostgreSQL 18, Prometheus/Grafana | Platform | I-2 |
| 10 | Evaluation harness and KPI report | Test | I-3 |
| 11 | CI pipeline (build, test, SonarQube, Trivy), Helm chart | DevSecOps | I-3 |
| 12 | Deployment to server, smoke tests, demo rehearsal | Release | I-4 |

## 6. Risk log

| # | Risk | Likelihood | Impact | Mitigation |
|---|---|---|---|---|
| R1 | Server details unknown until late | Medium | High | Two deployment paths: Docker Compose (single VM) and Helm (Kubernetes). Deploy early. |
| R2 | Build environment cannot reach Maven Central / Docker Hub | Occurred (AI workspace) | Medium | Java built in the CI or server environment. All Java logic isolated in plain classes that have unit tests. |
| R3 | Anomaly model misses the F1 target | Medium | High | Offline evaluation harness built before integration. Model and policy tuned on synthetic data with a fixed seed. |
| R4 | Too many alerts in the demo (looks like the baseline) | Medium | High | k-of-n persistence, grouping and cooldown suppression. All are measured. |
| R5 | Clock skew / late data corrupts windows | Medium | Medium | Event-time windows with a watermark and allowed lateness. Late-message counter. |
| R6 | Secrets leak into the repo | Low | High | `.env` is generated by a script and git-ignored. Trivy and gitleaks run in CI. |
| R7 | Last-minute deploy failure | Medium | Critical | Release target is 18:00. Smoke-test script. Rollback = previous image tag. |

## 7. Communication & tracking

- Task board: the iteration tasks above, updated every 2 hours.
- Daily stand-up notes appended to `docs/10-change-log.md`.
- Helpline for product questions: People Development, +91-7600775497.

## 8. Deliverables checklist (jury entry gate)

- [ ] Working system deployed on the server by 19 Dec, 23:00
- [ ] `docs/00`–`10`: plan, SRS, architecture, detailed design, security, test plan, test report, deployment runbook, user guide, demo script, change log
- [ ] KPI evidence: F1, mode accuracy, false-alarm reduction, alert latency, ingestion throughput
- [ ] Clean security scans (SonarQube, Trivy)
