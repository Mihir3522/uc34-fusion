# 07 · Deployment Runbook

**Deadline:** live on the server by **19 Dec 2026, 23:00 IST**. Internal target: **18:00**, so there are 5 hours of buffer.

## 1. Server requirements

| Item | Minimum |
|---|---|
| OS | Linux x86_64 (Ubuntu 22.04/24.04 or RHEL 9) |
| CPU / RAM / disk | 4 vCPU / 12 GB / 40 GB SSD (16 GB RAM recommended) |
| Software | Docker Engine 27+ with Compose v2, git, curl, jq, openssl |
| Network | Inbound TCP 9080 (app) and 3000 (Grafana, optional). Outbound to Docker Hub, quay.io and Maven Central during the build |

## 2. First deployment (single VM, Docker Compose) — about 25 minutes

```bash
git clone <repo-url> uc34 && cd uc34
./scripts/init-secrets.sh http://<SERVER-IP-OR-DNS>:9080     # writes deploy/.env (random secrets)
docker compose -f deploy/docker-compose.yml --env-file deploy/.env up -d --build
docker compose -f deploy/docker-compose.yml --env-file deploy/.env ps     # wait until all are running/healthy
```

Startup order is enforced with health checks: postgres → keycloak / kafka → kafka-init (topics) → services → gateway → simulator.

On first start, fusion-engine trains its bootstrap model in about 15 s. It then runs the 24 h hold-out evaluation in the background (about 1 minute) and stores both in MinIO. The comparison page shows the evaluation once it is done.

> **Note on the Java build.** The Java services have not yet been compiled against Maven Central. The workspace they were written in could not reach it. Their framework-free logic was compiled and unit-tested on JDK 21, and all files pass a syntax parse. The **first `--build` on the server is the first full Spring Boot 4 compile.** Run it early on 19 Dec and keep the log: `docker compose … build ingestion-service equipment-api 2>&1 | tee build.log`. If a Spring Boot 4 API detail fails to compile, fix it and rebuild. The faster loop is `cd services && mvn -q verify` with a JDK 25 on the server.

## 3. Verify (must pass before 23:00)

```bash
sudo apt-get install -y jq   # if missing
./scripts/smoke_test.sh      # sign-in, 401 check, 20 assets with health index, model, injected fault -> alert, latency
```

Then open `http://<server>:9080`. Sign in as `engineer`; the password is `DEMO_ENGINEER_PASSWORD` in `deploy/.env`.

Grafana: `http://<server>:3000` (admin / `GRAFANA_ADMIN_PASSWORD`), dashboard **UC34**.

Load test (FR-001):

```bash
set -a; source deploy/.env; set +a
python3 -m pip install httpx && python3 scripts/load_test.py --url http://localhost:9080/ingest/v1 --rate 3000 --seconds 30
```

## 4. Operations

| Task | Command |
|---|---|
| Logs | `docker compose -f deploy/docker-compose.yml logs -f fusion-engine equipment-api` |
| Restart one service | `docker compose … restart equipment-api` |
| Inject demo fault | `./scripts/demo_inject.sh PMP-07 bearing_wear` |
| Retrain model | Dashboard → Models → *Retrain from history* (engineer), or `POST /ai/v1/models/train` |
| Roll back the model | Dashboard → Models → *Activate* on the previous version |
| Roll back the release | `IMAGE_TAG=<previous> docker compose … up -d` |
| Stop / start | `docker compose … down` / `up -d` (volumes keep the data) |
| Reset everything (destroys data) | `docker compose … down -v` |
| Apply sign-in page settings after an upgrade (logo theme, Forgot password, mail server) | `./scripts/keycloak-apply.sh` — needed once on a Keycloak that already has the realm; a fresh install gets them from the realm file |
| Read the demo mail inbox (password-reset emails) | On the server open `http://127.0.0.1:8025` (in a Codespace: Ports tab → 8025). It is not reachable through the gateway |
| Use a real mail server | Set `SMTP_HOST`, `SMTP_PORT`, `SMTP_FROM`, `SMTP_STARTTLS=true`, `SMTP_AUTH=true`, `SMTP_USER`, `SMTP_PASSWORD` in `deploy/.env`, run `./scripts/keycloak-apply.sh`, then remove the `mailpit` service |
| MQTT transport (optional) | `./scripts/mqtt-passwd.sh && MQTT_ENABLED=true docker compose … --profile mqtt up -d` |

## 4a. Backup, recovery and retention

| Task | Command |
|---|---|
| Back up PostgreSQL (app + Keycloak) and MinIO (models, documents) | `bash scripts/backup.sh /var/backups/uc34` (keeps the newest 14; set `KEEP=`) |
| Schedule a daily backup | cron: `30 1 * * * cd /opt/uc34 && bash scripts/backup.sh /var/backups/uc34` |
| Restore (replaces current data, asks for confirmation) | `bash scripts/restore.sh /var/backups/uc34/<timestamp>` |

Retention inside the system: the `retention-purge` job deletes health history, threshold alarms and notifications older than the days set in Administration (default 30). Alerts and the audit trail are never purged. Kafka keeps raw telemetry for 48 hours.

Neither script has been run yet. Test a backup and a restore on the server before relying on them.

## 4b. Reporting access to the database

BI tools can connect as `uc34_readonly` (password `DB_READONLY_PASSWORD` in `deploy/.env`). PostgreSQL is not published outside the Docker network; to reach it from another machine add `ports: ["5432:5432"]` to the `postgres` service and restrict the port in the firewall. Views: `equipment.v_fleet_status`, `v_alert_daily`, `v_alarm_load_daily`, `v_health_hourly`.

## 5. Troubleshooting

| Symptom | Likely cause | Fix |
|---|---|---|
| Login loops or "invalid redirect" | `PUBLIC_BASE_URL` differs from the URL in the browser | Re-run `FORCE=1 ./scripts/init-secrets.sh http://<exact-host>:9080`, then `down -v && up -d` (the realm is imported on the first start only) |
| API returns 401 with a valid login | Token issuer ≠ `OIDC_ISSUER` | Same as above: the browser host must match `PUBLIC_BASE_URL` |
| Assets show "No data" | Simulator not running or key mismatch | `docker compose logs simulator ingestion-service`; same `DEVICE_BOOTSTRAP_SECRET` for both |
| Health index frozen / STALE | fusion-engine not consuming | `docker compose logs fusion-engine`; check `/ai/v1/stats` |
| Comparison page "evaluation still running" | Background evaluation not finished | Wait ~1–2 min after the first start |
| "Sign-in failed: Failed to fetch" after entering the password | Keycloak advertises `http://` behind an HTTPS proxy | `KC_HOSTNAME_BACKCHANNEL_DYNAMIC` must be `"false"` (the default in this compose file) and `PUBLIC_BASE_URL` must be the `https://` address |
| A page shows a bare 403 for an administrator | An upstream call failed | Fixed: the API now returns its own status and reason. Check `docker compose logs equipment-api` |
| `pull access denied for minio/minio` | That image is no longer published on Docker Hub | The compose file uses `cgr.dev/chainguard/minio` |
| `pip install` times out while building the Python images | TLS handshake from the newest Debian base fails on some networks | The Dockerfiles use `python:3.13-slim-bookworm` |
| No Forgot Password link on the sign-in page | The realm existed before the upgrade | `./scripts/keycloak-apply.sh` |
| Keycloak slow to start | First start builds and imports the realm | Wait up to 2 min (health check retries) |

## 6. Kubernetes (alternative)

```bash
kubectl create secret generic uc34-secrets --from-env-file=deploy/.env
helm upgrade --install uc34 deploy/helm/uc34 --set imageRegistry=<registry> --set imageTag=<tag> \
  --set publicBaseUrl=https://uc34.<domain> --set kafkaBootstrap=<kafka:9092> --set dbUrl=jdbc:postgresql://<pg>:5432/uc34
```

PostgreSQL, Kafka, Keycloak (with `deploy/keycloak/uc34-realm.json` imported), Valkey and MinIO are platform dependencies. Expose the services through the cluster gateway (APISIX ingress), using the same routes as `deploy/apisix/apisix.yaml`.
