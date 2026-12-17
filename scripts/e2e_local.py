"""Local real-time end-to-end test (no Docker): live simulator -> HTTP ingestion stand-in -> streaming
fusion engine -> alert policy. Measures throughput, window delay, alert latency and the demo scenario.

    DEVICE_BOOTSTRAP_SECRET=$(openssl rand -hex 32) python scripts/e2e_local.py --seconds 360

The ingestion stand-in checks device keys exactly like ingestion-service (SHA-256 of the HMAC-derived key).
"""
from __future__ import annotations

import argparse
import asyncio
import hashlib
import json
import os
import statistics
import sys
import threading
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "fusion-engine"))

import uvicorn  # noqa: E402
from fastapi import FastAPI, Header, HTTPException, Request  # noqa: E402

from app.core.engine import FusionEngine  # noqa: E402
from app.core.pipeline import T0, make_fleet, train_bundle  # noqa: E402
from app.core.policy import AssetPolicy  # noqa: E402
from uc34sim import live  # noqa: E402
from uc34sim.fleet import asset_ids  # noqa: E402


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--seconds", type=int, default=360)
    ap.add_argument("--inject-at", type=int, default=60)
    ap.add_argument("--out", default=str(ROOT / "docs" / "evidence" / "e2e_local.json"))
    args = ap.parse_args()
    secret = os.environ["DEVICE_BOOTSTRAP_SECRET"]
    ids = asset_ids()

    print("training bundle (4 h simulated history)...", flush=True)
    bundle = train_bundle(make_fleet(4, seed=1, faults=False, t0=T0), "e2e")
    engine = FusionEngine(bundle, allowed_lateness=1.0)
    policies = {a: AssetPolicy() for a in ids}
    hashes = {f"dev-{a}": hashlib.sha256(live.device_key(secret, f"dev-{a}").encode()).hexdigest() for a in ids}
    stats = {"batches": 0, "readings": 0, "rejected": 0, "windows": 0, "baseline": 0, "emit_delay": [],
             "alerts": [], "labels": [], "hi": {}}
    lock = threading.Lock()

    app = FastAPI()

    @app.post("/ingest/v1/telemetry")
    async def telemetry(req: Request, x_device_id: str = Header(), x_api_key: str = Header()):
        if hashes.get(x_device_id) != hashlib.sha256(x_api_key.encode()).hexdigest():
            stats["rejected"] += 1
            raise HTTPException(401)
        body = json.loads(await req.body())
        if f"dev-{body['assetId']}" != x_device_id:
            raise HTTPException(400)
        rd = [(r["sensor"], r["ts"] / 1000, r["value"]) for r in body["readings"]]
        with lock:
            engine.ingest(body["assetId"], rd)
            stats["batches"] += 1
            stats["readings"] += len(rd)
            res, alarms = engine.flush(body["assetId"])
            now = time.time()
            for r in res:
                stats["windows"] += 1
                stats["emit_delay"].append(now - r["windowEnd"] / 1000)
                stats["hi"].setdefault(r["assetId"], []).append((r["windowEnd"] / 1000, r["healthIndex"]))
                if r["anomalous"] and r["assetId"] == "PMP-07":
                    ew = stats.setdefault("pmp07_drivers", dict(r["contributions"]))
                    for k_, v_ in r["contributions"].items():
                        ew[k_] += 0.1 * (v_ - ew[k_])
                ev = policies[r["assetId"]].step(r["windowEnd"] / 1000, r["anomalous"])
                if ev and ev.kind in ("created", "reopened"):
                    top = sorted(r["contributions"].items(), key=lambda kv: -kv[1])[:2]
                    stats.setdefault("alert_index", {})[r["assetId"]] = len(stats["alerts"])
                    stats["alerts"].append({"assetId": r["assetId"], "kind": ev.kind, "windowEnd": r["windowEnd"] / 1000,
                                            "createdAt": time.time(), "latencyS": round(time.time() - r["windowEnd"] / 1000, 3),
                                            "mode": r["mode"], "topDrivers": top, "healthIndex": r["healthIndex"]})
                    print(f"  ALERT {ev.kind} {r['assetId']} drivers={top} latency={stats['alerts'][-1]['latencyS']}s", flush=True)
            stats["baseline"] += len(alarms)
        return {"accepted": len(rd)}

    @app.post("/ingest/v1/labels")
    async def labels(req: Request):
        stats["labels"].append(json.loads(await req.body()))
        return {}

    server = uvicorn.Server(uvicorn.Config(app, host="127.0.0.1", port=18081, log_level="warning"))
    threading.Thread(target=server.run, daemon=True).start()
    time.sleep(1.5)

    fleet = live.Fleet(ids, horizon_s=args.seconds + 600, fault_rate=0.0, seed=100, duty_assets=("PMP-07",))

    def injector():
        time.sleep(args.inject_at)
        ev = fleet.inject("PMP-07", "bearing_wear", 600, 0, 0.9)
        print(f"  injected bearing_wear on PMP-07 starting {time.strftime('%X', time.localtime(ev['start']))}", flush=True)
        stats["injected"] = ev

    threading.Thread(target=injector, daemon=True).start()
    t_start = time.time()

    async def run():
        try:
            await asyncio.wait_for(live.stream(fleet, "http://127.0.0.1:18081/ingest/v1", secret, True), args.seconds)
        except asyncio.TimeoutError:
            pass

    print(f"streaming 20 assets for {args.seconds}s ...", flush=True)
    asyncio.run(run())
    dur = time.time() - t_start
    d = sorted(stats["emit_delay"])
    inj = stats.get("injected")
    pmp7 = [a for a in stats["alerts"] if a["assetId"] == "PMP-07"]
    hi7 = stats["hi"].get("PMP-07", [])
    hi_before = [h for t, h in hi7 if inj and t < inj["start"]]
    hi_after = [h for t, h in hi7 if inj and t >= inj["start"]]
    out = {
        "durationS": round(dur, 1),
        "assets": len(ids),
        "readingsPerSecond": round(stats["readings"] / dur, 1),
        "batches": stats["batches"],
        "rejectedBatches": stats["rejected"],
        "windows": stats["windows"],
        "windowEmitDelayS": {"p50": round(d[len(d) // 2], 3), "p95": round(d[int(0.95 * len(d))], 3), "max": round(d[-1], 3)},
        "lateDropped": engine.stats.late_dropped,
        "thresholdBaselineAlarms": stats["baseline"],
        "fusionAlerts": stats["alerts"],
        "alertLatencyS": {"max": max((a["latencyS"] for a in stats["alerts"]), default=None)},
        "injectedFault": inj,
        "pmp07": {
            "alertsCreated": sum(1 for a in pmp7 if a["kind"] == "created"),
            "detectionDelayFromFaultStartS": round(pmp7[0]["windowEnd"] - inj["start"], 1) if pmp7 and inj else None,
            "driversAtAlert": pmp7[0]["topDrivers"] if pmp7 else None,
            "driversAtEnd": {k: round(v, 3) for k, v in stats.get("pmp07_drivers", {}).items()},
            "healthBefore": round(statistics.median(hi_before), 1) if hi_before else None,
            "healthMinAfter": round(min(hi_after), 1) if hi_after else None,
        },
        "assetsWithHealthIndex": len(stats["hi"]),
        "engineProcessingMsPerWindow": round(engine.stats.last_window_proc_ms, 3),
    }
    Path(args.out).parent.mkdir(parents=True, exist_ok=True)
    Path(args.out).write_text(json.dumps(out, indent=1, default=float))
    print(json.dumps({k: v for k, v in out.items() if k != "fusionAlerts"}, indent=1, default=float))
    server.should_exit = True


if __name__ == "__main__":
    main()
