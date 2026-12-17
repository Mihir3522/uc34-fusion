# 02 · Architecture (High-Level Design)

## 1. Architectural principles

1. **Standalone and integration-ready.** The system connects to the outside world only through versioned REST APIs (via the gateway) and Kafka topics. There is no shared code or database with Amnex products (rule 1).
2. **Right language for the job.** Java/Spring Boot runs every business service: ingestion, alert lifecycle, comparison, audit. Python/FastAPI is used **only** for the AI work: alignment, mode, anomaly and health scoring (rule 4).
3. **Event-driven.** Kafka decouples ingestion from analytics, so each stage scales on its own.
4. **Secure by default.** Every user call carries a Keycloak JWT that is validated at the gateway **and** in each service. Devices use hashed API keys. Secrets come from the environment or Vault.
5. **Explainable by construction.** The model's own decomposition produces the anomaly drivers.

## 2. Context

```mermaid
flowchart LR
  subgraph Field["Field (simulated — no live client data)"]
    D1[Pump skids PMP-01..10]
    D2[Mobile pump units MOB-01..10]
  end
  D1 & D2 -- "HTTPS batch / MQTT\n(device API key)" --> SYS[UC34 Fusion & Equipment Intelligence]
  U1[Equipment Operator] & U2[Reliability Engineer] & U3[Fleet / Plant Manager] -- "Browser (OIDC)" --> SYS
  SYS -. "Future: REST + Kafka after jury selection" .-> AMX[Samarth / Trackous / Eargo]
```

## 3. Containers

```mermaid
flowchart TB
  SIM[sensor-simulator\nPython] -- HTTPS batch --> GW
  SIM -. MQTT .-> MQ[(Mosquitto)]
  GW[APISIX API Gateway\nroutes, rate limits, headers]
  GW -- /ingest --> ING[ingestion-service\nJava 25 · Spring Boot 4]
  MQ --> ING
  ING -- telemetry.raw --> K[(Kafka)]
  ING <--> VK[(Valkey\nkey cache, rate counters)]
  ING <--> PG[(PostgreSQL 18)]
  K -- telemetry.raw --> FE[fusion-engine\nPython 3.13 · FastAPI]
  FE -- fusion.windows\nbaseline.alarms --> K
  FE <--> MINIO[(MinIO\nmodel registry)]
  K -- fusion.windows\nbaseline.alarms\ntelemetry.labels --> API[equipment-api\nJava 25 · Spring Boot 4]
  API <--> PG
  WEB[web\nReact + TypeScript] -- /api --> GW
  GW -- /api --> API
  GW -- /ai --> FE
  KC[Keycloak] -. OIDC/JWKS .- GW & API & FE & WEB
  PROM[Prometheus] -. scrape .-> ING & API & FE
  GRAF[Grafana] --> PROM
```

| Container | Tech | Owns | Module |
|---|---|---|---|
| ingestion-service | Java 25, Spring Boot 4, Spring Kafka, Paho MQTT, Lettuce | schema `ingestion` (devices) | DOM-01 |
| fusion-engine | Python 3.13, FastAPI, NumPy, scikit-learn, confluent-kafka | model bundles in MinIO | DOM-02, DOM-03, DOM-04, HI scoring, threshold baseline |
| equipment-api | Java 25, Spring Boot 4, Spring Kafka, Spring Data JPA, Flyway | schema `equipment` (assets, health, alerts, alarms, labels, audit) | DOM-05, DOM-06 |
| web | React 18, TypeScript, Vite, oidc-client-ts, Recharts, nginx | — | Dashboard |
| sensor-simulator | Python 3.13, NumPy | — | Data |
| Platform | Keycloak 26, APISIX 3, Kafka 4 (KRaft), Valkey 8, MinIO, PostgreSQL 18, Mosquitto 2, Prometheus, Grafana | — | Common |

## 4. Event flow (one second of data)

```mermaid
sequenceDiagram
  participant Dev as Device (asset)
  participant Ing as ingestion-service
  participant K as Kafka
  participant FE as fusion-engine
  participant API as equipment-api
  participant UI as Dashboard
  Dev->>Ing: POST /ingest/v1/telemetry (batch, X-Device-Id, X-Api-Key)
  Ing->>Ing: verify key hash (Valkey cache) · validate schema
  Ing->>K: telemetry.raw (key = assetId)
  K->>FE: readings
  FE->>FE: buffer per asset · watermark closes window t
  FE->>FE: features → mode → per-mode score + contributions → HI
  FE->>FE: per-sensor fixed thresholds (baseline)
  FE->>K: fusion.windows / baseline.alarms
  K->>API: window result
  API->>API: AlertPolicy: k-of-n persistence · grouping · cooldown suppression
  API->>API: persist health + alert + audit
  UI->>API: GET /api/v1/assets, /alerts (poll 2 s)
```

## 5. Key design decisions (ADR summary)

| ADR | Decision | Alternatives | Rationale |
|---|---|---|---|
| ADR-01 | Kafka as the backbone; topics keyed by `assetId` | Direct HTTP between services | Ordering per asset, replay for evaluation, independent scaling |
| ADR-02 | Event-time sliding windows (10 s length, 1 s step) with a 2 s watermark | Processing-time windows | No leakage and robust to network jitter (FR-002) |
| ADR-03 | Per-asset × per-mode Gaussian model (shrinkage covariance, Mahalanobis distance) | Isolation Forest, LSTM autoencoder | Exact additive per-feature contributions (FR-005); trains in seconds; small enough for edge devices. PyOD's Isolation Forest and ECOD were benchmarked on the same hold-out data and scored lower (06 §2.2). |
| ADR-04 | Mode classifier = Random Forest on load-independent features | Rules | ≥ 90 % accuracy; learns asset-specific operating points |
| ADR-05 | Alert policy (persistence, grouping, suppression) in Java | In Python | Business rules and lifecycle sit with the persisted alert state and audit. The Python harness mirrors the policy for offline KPIs. |
| ADR-06 | APISIX in standalone (YAML) mode; JWTs validated **in every service** | Kong; token check only at the gateway | No etcd needed; routing, rate limits and headers at the edge. Validating in each service (zero-trust) keeps them secure even when reached inside the network. APISIX `openid-connect` can be added at the edge later. |
| ADR-09 | Stream processing in a plain Python Kafka consumer (confluent-kafka) with our own event-time windowing | Faust/Bytewax, Flink | The windowing is about 150 lines and shared with the batch/training path (no train/serve skew). It is easy to test, and Flink would add a JVM cluster for 1–5 k msg/s. Kafka consumer groups give horizontal scale. |
| ADR-07 | Device auth = per-device API key, stored as SHA-256 hash; keys derived from a bootstrap secret | mTLS | Fits the sprint time-box; mTLS is the production upgrade path (04 §5) |
| ADR-08 | Dashboard polls every 2 s | WebSocket/SSE | Works through any proxy; latency budget allows it |

## 6. Deployment views

- **Single VM (default):** `deploy/docker-compose.yml`. Every container runs on one host; only APISIX (port 9080) and Grafana are exposed.
- **Kubernetes:** `deploy/helm/uc34`. Each service is a Deployment with an HPA. Kafka, Postgres and Keycloak are expected as managed or operator-installed dependencies.

## 7. Scalability

- Kafka partitions = 6 for `telemetry.raw`. fusion-engine replicas join one consumer group, so assets are spread across replicas (state per asset lives on one consumer).
- ingestion-service is stateless and scales horizontally.
- equipment-api partitions consumption by `assetId`. The alert state per asset is guarded by a row-level lock in PostgreSQL.

## 8. Edge deployment (deferred, designed)

The scorer only needs a mean vector, a precision matrix and the threshold per (asset, mode), plus a small tree ensemble for mode. The bundle can be exported to JSON (`/ai/v1/models/{v}/export`) and run on an edge gateway in about 200 lines of NumPy, or in pure Java. The edge sends only `fusion.windows` upstream, which cuts bandwidth by roughly 99 %.

## 9. Integration path to Amnex products (post-selection)

| Product | Integration |
|---|---|
| Trackous (mobility) | Consume its CAN/GPS feed into `telemetry.raw` through a connector; push alerts back via webhook |
| Samarth (industrial) | REST `GET /api/v1/assets/{id}/health`, `GET /api/v1/alerts` |
| Common platform | Replace the local Keycloak realm with the platform IAM; register APIs in the platform gateway |
