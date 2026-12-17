"""fusion-engine FastAPI application (Python is used only for AI work, per rule 4)."""
from __future__ import annotations

import logging
import threading
import time
import uuid
from contextlib import asynccontextmanager

import numpy as np
from fastapi import BackgroundTasks, Depends, FastAPI, HTTPException
from fastapi.responses import JSONResponse, PlainTextResponse
from prometheus_client import CONTENT_TYPE_LATEST, generate_latest
from pydantic import BaseModel, Field

from .config import settings
from .core.engine import FusionEngine
from .core.models import ModelBundle
from .core.pipeline import T0, evaluate, make_fleet, train_bundle
from .registry import ModelRegistry
from .worker import KafkaWorker
from .security import Principal, current_user, require

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s %(message)s")
log = logging.getLogger("fusion-engine")


class State:
    registry: ModelRegistry
    engine: FusionEngine | None = None
    worker = None
    jobs: dict[str, dict] = {}
    ready = False


S = State()


def _train_and_register(train_h: float, eval_h: float, user: str, activate: bool, job_id: str | None = None) -> str:
    version = ModelRegistry.new_version()
    if job_id:
        S.jobs[job_id].update(status="TRAINING", version=version)
    train = make_fleet(train_h, seed=1, faults=False, t0=T0)
    bundle = train_bundle(train, version)
    report = None
    if eval_h > 0:
        if job_id:
            S.jobs[job_id]["status"] = "EVALUATING"
        test = make_fleet(eval_h, seed=2, faults=True, t0=T0 + train_h * 3600)
        report = evaluate(bundle, test)
        report.update(trainHours=train_h, modelVersion=version)
        bundle.metrics = {k: v for k, v in report.items() if k != "perAsset"}
    S.registry.save(bundle, report, user)
    if activate:
        S.registry.activate(version)
        if S.engine:
            S.engine.swap_bundle(bundle)
    if job_id:
        S.jobs[job_id].update(status="DONE", finishedAt=time.time(), metrics=bundle.metrics)
    return version


def _bootstrap() -> None:
    S.registry = ModelRegistry()
    v = S.registry.active_version()
    bundle = S.registry.load(v) if v else None
    if bundle is None:
        log.info("No active model — training bootstrap model from simulated history")
        train = make_fleet(settings.bootstrap_train_hours, seed=1, faults=False, t0=T0)
        bundle = train_bundle(train, ModelRegistry.new_version())
        S.registry.save(bundle, None, "bootstrap")
        S.registry.activate(bundle.version)
        if settings.bootstrap_eval_hours > 0:
            def _eval(b: ModelBundle = bundle):
                test = make_fleet(settings.bootstrap_eval_hours, seed=2, faults=True,
                                  t0=T0 + settings.bootstrap_train_hours * 3600)
                rep = evaluate(b, test)
                rep.update(trainHours=settings.bootstrap_train_hours, modelVersion=b.version)
                b.metrics = {k: v for k, v in rep.items() if k != "perAsset"}
                S.registry.save(b, rep, "bootstrap")
                log.info("Bootstrap evaluation done: F1=%s", rep["methods"]["fusion"]["f1"])
            threading.Thread(target=_eval, daemon=True).start()
    S.engine = FusionEngine(bundle, settings.allowed_lateness_s)
    if settings.kafka_enabled:
        S.worker = KafkaWorker(S.engine)
        S.worker.start()
    S.ready = True
    log.info("fusion-engine ready with model %s", bundle.version)


@asynccontextmanager
async def lifespan(app: FastAPI):
    threading.Thread(target=_bootstrap, daemon=True).start()
    yield
    if S.worker:
        S.worker.stop_evt.set()


app = FastAPI(title="UC34 fusion-engine", version="1.0.0", lifespan=lifespan,
              docs_url="/ai/v1/docs", openapi_url="/ai/v1/openapi.json")


# ---------------------------------------------------------------- ops (unauthenticated, not routed publicly)
@app.get("/healthz")
def healthz():
    return {"status": "UP" if S.ready else "STARTING"}


@app.get("/metrics")
def metrics():
    return PlainTextResponse(generate_latest(), media_type=CONTENT_TYPE_LATEST)


# ---------------------------------------------------------------- API
@app.get("/ai/v1/stats")
def stats(_: Principal = Depends(current_user)):
    if not S.engine:
        return {"ready": False}
    st = S.engine.stats
    up = max(1e-6, time.time() - st.started)
    return {"ready": S.ready, "kafkaConnected": bool(S.worker and S.worker.connected),
            "modelVersion": S.engine.bundle.version, "assets": len(S.engine.streams),
            "readings": st.readings, "readingsPerSecond": round(st.readings / up, 1), "windows": st.windows,
            "anomalousWindows": st.anomalous_windows, "baselineAlarms": st.baseline_alarms,
            "lateDropped": st.late_dropped, "lastWindowProcessingMs": round(st.last_window_proc_ms, 3)}


@app.get("/ai/v1/assets/{asset_id}/latest")
def latest(asset_id: str, _: Principal = Depends(current_user)):
    if not S.engine or asset_id not in S.engine.latest:
        raise HTTPException(404, "No window yet for asset")
    return S.engine.latest[asset_id]


@app.get("/ai/v1/models")
def list_models(_: Principal = Depends(current_user)):
    return S.registry.list()


@app.get("/ai/v1/models/active")
def active_model(_: Principal = Depends(current_user)):
    v = S.registry.active_version()
    return S.registry.metadata(v) if v else JSONResponse({"detail": "none"}, 404)


class TrainRequest(BaseModel):
    trainHours: float = Field(4, ge=1, le=24)
    evalHours: float = Field(24, ge=0, le=72)


@app.post("/ai/v1/models/train", status_code=202)
def train(req: TrainRequest, bg: BackgroundTasks,
          p: Principal = Depends(require("RELIABILITY_ENGINEER", "ADMIN"))):
    job_id = str(uuid.uuid4())
    S.jobs[job_id] = {"jobId": job_id, "status": "QUEUED", "requestedBy": p.username, "createdAt": time.time()}
    # Maker-checker: a trained model is never activated automatically; a second person activates it.
    bg.add_task(_train_and_register, req.trainHours, req.evalHours, p.username, False, job_id)
    log.info("AUDIT model.train requested by %s job=%s", p.username, job_id)
    return S.jobs[job_id]


@app.get("/ai/v1/models/jobs/{job_id}")
def job(job_id: str, _: Principal = Depends(current_user)):
    if job_id not in S.jobs:
        raise HTTPException(404)
    return S.jobs[job_id]


@app.post("/ai/v1/models/{version}/activate")
def activate(version: str, p: Principal = Depends(require("RELIABILITY_ENGINEER", "ADMIN"))):
    b = S.registry.load(version)
    if b is None:
        raise HTTPException(404, "Unknown version")
    trained_by = (S.registry.metadata(version) or {}).get("trainedBy")
    if trained_by and trained_by != "bootstrap" and trained_by.lower() == p.username.lower():
        raise HTTPException(409, "Maker-checker: a model cannot be activated by the person who trained it")
    S.registry.activate(version)
    S.engine.swap_bundle(b)
    log.info("AUDIT model.activate %s by %s", version, p.username)
    return {"active": version}


@app.get("/ai/v1/models/{version}/export")
def export(version: str, _: Principal = Depends(require("RELIABILITY_ENGINEER", "ADMIN"))):
    b = S.registry.load(version)
    if b is None:
        raise HTTPException(404)
    return PlainTextResponse(b.export_edge_json(), media_type="application/json")


@app.get("/ai/v1/evaluation/latest")
def evaluation(_: Principal = Depends(current_user)):
    v = S.registry.active_version()
    rep = S.registry.evaluation(v) if v else None
    if rep is None:
        raise HTTPException(404, "Evaluation not available yet")
    return rep


class ScoreRequest(BaseModel):
    assetId: str
    window: dict[str, float]  # bucket-field medians, e.g. {"vib_rms": 2.4, ...}


@app.post("/ai/v1/score")
def score(req: ScoreRequest, _: Principal = Depends(current_user)):
    """Stateless scoring of one feature window (diagnostics / integration testing)."""
    from .core.models import MODES, SENSORS, anomaly_matrix
    from .core.windowing import BUCKET_FIELDS
    w = np.array([[req.window.get(f, np.nan) for f in BUCKET_FIELDS]], dtype=float)
    b = S.engine.bundle
    m, conf = b.mode.predict(w)
    ratio, shares = b.anomaly.score(req.assetId, m, anomaly_matrix(w))
    return {"mode": MODES[int(m[0])], "modeConfidence": float(conf[0]), "scoreRatio": float(ratio[0]),
            "anomalous": bool(ratio[0] > 1), "contributions": dict(zip(SENSORS, map(float, shares[0])))}
