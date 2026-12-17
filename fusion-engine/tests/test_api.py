"""API smoke tests (Kafka off, auth toggled)."""
import os
import tempfile
import time

os.environ.setdefault("KAFKA_ENABLED", "false")
os.environ.setdefault("AUTH_DISABLED", "true")
os.environ.setdefault("BOOTSTRAP_TRAIN_HOURS", "1")
os.environ.setdefault("BOOTSTRAP_EVAL_HOURS", "0")
os.environ.setdefault("MODEL_DIR", tempfile.mkdtemp(prefix="uc34-models-"))

import pytest  # noqa: E402
from fastapi.testclient import TestClient  # noqa: E402

from app.config import settings  # noqa: E402
from app.main import S, app  # noqa: E402


@pytest.fixture(scope="module")
def client():
    with TestClient(app) as c:
        for _ in range(240):
            if S.ready:
                break
            time.sleep(0.5)
        assert S.ready
        yield c


def test_health_and_metrics(client):
    assert client.get("/healthz").json()["status"] == "UP"
    assert "fusion_readings_total" in client.get("/metrics").text


def test_models_listed_and_active(client):
    ms = client.get("/ai/v1/models").json()
    assert any(m["active"] for m in ms)
    assert client.get("/ai/v1/models/active").status_code == 200


def test_score_window(client):
    w = {"vib_rms": 2.4, "vib_kurt": 2.2, "cur_mean": 50, "cur_std": 0.7, "pres_mean": 6.0, "pres_std": 0.03,
         "temp": 52, "speed": 0}
    r = client.post("/ai/v1/score", json={"assetId": "PMP-01", "window": w}).json()
    assert r["mode"] in ("idle", "load", "transit")
    assert abs(sum(r["contributions"].values()) - 1) < 1e-6 or sum(r["contributions"].values()) == 0


def test_stats_and_export(client):
    assert client.get("/ai/v1/stats").json()["ready"]
    v = client.get("/ai/v1/models/active").json()["version"]
    exp = client.get(f"/ai/v1/models/{v}/export").json()
    assert exp["version"] == v and exp["models"]


def test_auth_required_when_enabled(client):
    object.__setattr__(settings, "auth_disabled", False)
    try:
        assert client.get("/ai/v1/models").status_code == 401
        assert client.post("/ai/v1/models/train", json={}).status_code == 401
        assert client.get("/healthz").status_code == 200
    finally:
        object.__setattr__(settings, "auth_disabled", True)


def test_trainer_cannot_activate_own_model(client):
    """Maker-checker: the person who trained a version cannot activate it."""
    from app.core.models import ModelBundle

    active = S.registry.active_version()
    b = S.registry.load(active)
    mine = ModelBundle(version="v-test-own", mode=b.mode, anomaly=b.anomaly)
    S.registry.save(mine, None, "test-user")
    assert client.post("/ai/v1/models/v-test-own/activate").status_code == 409
    other = ModelBundle(version="v-test-other", mode=b.mode, anomaly=b.anomaly)
    S.registry.save(other, None, "someone-else")
    assert client.post("/ai/v1/models/v-test-other/activate").status_code == 200
    assert client.post(f"/ai/v1/models/{active}/activate").status_code == 200
