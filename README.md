# UC34 · Multisensor Fusion & Equipment Intelligence

**SARJAN 2.0 · SARJAN-2027-T07-UC34 · Industrial / Mobility BUs · Common Accelerator**

A standalone engine that ingests sensor streams arriving at different rates and aligns them into leakage-free windows. It then:
- detects the operating mode (idle / load / transit);
- learns normal multivariate behaviour **per asset and per mode**;
- computes a **0–100 health index**;
- raises **one explained alert per fault episode** instead of a flood of threshold alarms.

## Results (hold-out: 20 assets × 24 h unseen data, 109 injected faults)

| KPI | Target | Threshold baseline | **Fusion** |
|---|---|---|---|
| False alarms / asset / day | ≥ 50 % reduction | 424.6 | **1.05 (−99.8 %)** |
| Anomaly detection F1 | ≥ 0.70 | 0.35 | **0.91** |
| Faults detected | — | 69 / 109 | **108 / 109** |
| Mean detection delay | earlier | 172 s | **97 s** |
| Mode accuracy | ≥ 90 % | — | **99.3 %** |
| Alert latency | ≤ 5 s | — | **1.1 s** (real-time e2e) |
| Ingestion | ≥ 1,000 msg/s | — | **1,379 msg/s** live fleet (22 min) |
| Assets with health index | all | 0 | **20 / 20** |

Evidence is in `docs/evidence/`; full numbers are in `docs/06-test-report.md`.

## Architecture

`simulator → APISIX → ingestion-service (Java) → Kafka → fusion-engine (Python AI) → Kafka → equipment-api (Java) → PostgreSQL ← React dashboard`

Platform: Keycloak, APISIX, Kafka, Valkey, MinIO, PostgreSQL 18, Prometheus, Grafana. See `docs/02-architecture.md`.

| Module | Where |
|---|---|
| DOM-01 Stream Ingestion | `services/ingestion-service` |
| DOM-02 Alignment & Windowing | `fusion-engine/app/core/windowing.py` |
| DOM-03 Operating Mode Detector | `fusion-engine/app/core/models.py` (`ModeDetector`) |
| DOM-04 Anomaly Engine | `fusion-engine/app/core/models.py` (`AnomalyEngine`) |
| DOM-05 Health Index & Alerts | `fusion-engine` (HI) + `services/equipment-api` (alert policy, lifecycle) |
| DOM-06 Comparison Analytics | `services/equipment-api/.../comparison`, `fusion-engine/app/core/pipeline.py` |

## Common platform modules

All 29 common modules have an implementation; depth varies.

| Status | Modules |
|---|---|
| Built | Identity & Access, Role & Permission, Audit Trail, Dashboard & Visualisation, API Gateway, Data Ingestion & Processing, Event Streaming, Model Registry & Serving, AI Evaluation & Benchmarking, Observability, Test Automation, Notification Service, Reporting & Export, Administration Console, Workflow & Approval (maker-checker), Localization (en / hi / gu), **Configuration & Feature Flags**, **Scheduler & Background Jobs**, **File & Document Management**, **Help & User Guidance**, **Product & External Connectors**, **Backup, Recovery & Retention** |
| Basic | User/Organisation/Tenant management (user and role management built; single organisation and tenant), Master & Reference Data (seeded assets), Human-in-the-Loop Review (acknowledge / resolve / approve), AI Observability & Cost (metrics, no cost), Security Services (no Vault deployed), CI/CD and Deployment (written, to be run on the server) |

## Quick start

```bash
./scripts/init-secrets.sh http://<server>:9080
docker compose -f deploy/docker-compose.yml --env-file deploy/.env up -d --build
./scripts/smoke_test.sh
```

The full runbook is `docs/07-deployment-runbook.md`.

## Documentation (SDLC)

| Doc | Content |
|---|---|
| `docs/00-project-plan.md` | Method, iterations, WBS, risks |
| `docs/01-requirements-srs.md` | FR/NFR, users, data, traceability |
| `docs/02-architecture.md` | HLD, containers, ADRs |
| `docs/03-detailed-design.md` | APIs, topics, schema, algorithms, tuning record |
| `docs/04-security.md` | Controls, threat model |
| `docs/05-test-plan.md` | Strategy, acceptance mapping |
| `docs/06-test-report.md` | Results and evidence |
| `docs/07-deployment-runbook.md` | Deploy, verify, operate, troubleshoot |
| `docs/08-user-guide.md` | How each role uses it |
| `docs/09-demo-script.md` | Jury demo |
| `docs/10-change-log.md` | Iteration notes |
| `database/README.md` | PostgreSQL 18 database: roles, tables, integrity rules, views, standalone install |

## Rules of play compliance

- Separate, standalone system: no Amnex code.
- Approved stack only.
- No live client data.
- No secrets in code.
- Sign-in and server-side permission checks everywhere.
