"""Live fleet streamer: sends real-time multi-rate telemetry to the ingestion API.

    python -m uc34sim.live --ingest-url http://apisix:9080/ingest/v1 --assets 20

Every second, each asset posts one HTTPS batch with all samples of the last second
(~68 readings per asset -> ~1,360 readings/s for 20 assets). Devices authenticate
with ``X-Device-Id`` / ``X-Api-Key``; keys are derived from DEVICE_BOOTSTRAP_SECRET
(env) exactly as the ingestion-service derives them, so no key is stored in code.

Demo control (internal port, token-protected):
    POST /inject {"assetId": "PMP-07", "faultType": "bearing_wear", "durationS": 600, "delayS": 30}
"""
from __future__ import annotations

import argparse
import asyncio
import hashlib
import hmac
import json
import logging
import os
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

import httpx

from .fleet import FAULT_TYPES, asset_ids, build_timeline, inject_fault, render

log = logging.getLogger("simulator")


def device_id(asset: str) -> str:
    return f"dev-{asset}"


def device_key(secret: str, dev: str) -> str:
    return hmac.new(secret.encode(), dev.encode(), hashlib.sha256).hexdigest()


class Fleet:
    def __init__(self, assets: list[str], horizon_s: int, fault_rate: float, seed: int,
                 duty_assets: tuple[str, ...] = ()):
        self.t0 = float(int(time.time()))
        self.timelines = {a: build_timeline(a, self.t0, horizon_s, seed=seed,
                                            faults=fault_rate > 0 and a not in duty_assets,
                                            fault_rate_per_hour=fault_rate, continuous_duty=a in duty_assets)
                          for a in assets}
        self.lock = threading.Lock()
        self.pending_labels: list[dict] = []
        self.sent_labels: set[tuple] = set()

    def inject(self, asset: str, fault: str, duration: int, delay: int, severity: float = 0.9) -> dict:
        if asset not in self.timelines or fault not in FAULT_TYPES:
            raise ValueError("unknown asset or fault type")
        tl = self.timelines[asset]
        idx = int(time.time() - self.t0) + delay
        with self.lock:
            ev = inject_fault(tl, fault, idx, duration, severity)
        return ev.to_dict()

    def due_labels(self, now: float) -> list[dict]:
        out = []
        for tl in self.timelines.values():
            for f in tl.faults:
                k = (f.asset_id, f.start)
                if f.start <= now and k not in self.sent_labels:
                    self.sent_labels.add(k)
                    out.append(f.to_dict())
        return out


async def stream(fleet: Fleet, url: str, secret: str, verify: bool | str) -> None:
    keys = {a: device_key(secret, device_id(a)) for a in fleet.timelines}
    limits = httpx.Limits(max_connections=40, max_keepalive_connections=40)
    async with httpx.AsyncClient(timeout=5.0, limits=limits, verify=verify) as client:
        sec = int(time.time() - fleet.t0)
        sent = errors = 0
        t_report = time.time()
        while True:
            target = fleet.t0 + sec + 1           # bucket (t0+sec, t0+sec+1] is complete at this wall time
            delay = target - time.time()
            if delay > 0:
                await asyncio.sleep(delay)
            tasks = []
            for a, tl in fleet.timelines.items():
                if sec >= tl.n:
                    continue
                with fleet.lock:
                    sig = render(tl, sec, sec + 1, seed=1000 + sec)
                readings = [{"sensor": s, "ts": int(round(t * 1000)), "value": round(float(v), 4)}
                            for s, (ts, vs) in sig.items() for t, v in zip(ts, vs)]
                body = {"assetId": a, "readings": readings}
                headers = {"X-Device-Id": device_id(a), "X-Api-Key": keys[a], "Content-Type": "application/json"}
                tasks.append(client.post(f"{url}/telemetry", content=json.dumps(body), headers=headers))
                sent += len(readings)
            res = await asyncio.gather(*tasks, return_exceptions=True)
            errors += sum(1 for r in res if isinstance(r, Exception) or r.status_code >= 300)
            for lab in fleet.due_labels(time.time()):
                dev = device_id(lab["assetId"])
                try:
                    await client.post(f"{url}/labels", json=lab,
                                      headers={"X-Device-Id": dev, "X-Api-Key": keys[lab["assetId"]]})
                except Exception as e:  # labels are best-effort (evaluation only)
                    log.warning("label post failed: %s", e)
            if time.time() - t_report >= 10:
                log.info("sent %.0f readings/s, %d failed batches", sent / (time.time() - t_report), errors)
                sent = errors = 0
                t_report = time.time()
            sec += 1


def control_server(fleet: Fleet, port: int, token: str) -> None:
    class H(BaseHTTPRequestHandler):
        def do_POST(self):  # noqa: N802
            if not token or not hmac.compare_digest(self.headers.get("Authorization", ""), f"Bearer {token}"):
                self.send_response(401)
                self.end_headers()
                return
            try:
                body = json.loads(self.rfile.read(int(self.headers.get("Content-Length", 0))))
                ev = fleet.inject(body["assetId"], body.get("faultType", "bearing_wear"),
                                  int(body.get("durationS", 600)), int(body.get("delayS", 30)),
                                  float(body.get("severity", 0.9)))
                self.send_response(200)
                self.end_headers()
                self.wfile.write(json.dumps(ev).encode())
            except Exception as e:
                self.send_response(400)
                self.end_headers()
                self.wfile.write(str(e).encode())

        def log_message(self, *args):
            pass

    srv = ThreadingHTTPServer(("0.0.0.0", port), H)  # noqa: S104 - container-internal port
    threading.Thread(target=srv.serve_forever, daemon=True).start()


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--ingest-url", default=os.getenv("INGEST_URL", "http://apisix:9080/ingest/v1"))
    ap.add_argument("--assets", type=int, default=int(os.getenv("SIM_ASSETS", "20")))
    ap.add_argument("--fault-rate", type=float, default=float(os.getenv("SIM_FAULT_RATE_PER_HOUR", "0.1")))
    ap.add_argument("--seed", type=int, default=int(os.getenv("SIM_SEED", "100")))
    ap.add_argument("--control-port", type=int, default=int(os.getenv("SIM_CONTROL_PORT", "8090")))
    args = ap.parse_args()
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")
    secret = os.environ["DEVICE_BOOTSTRAP_SECRET"]
    n = max(2, args.assets)
    ids = asset_ids(n // 2, n - n // 2)
    duty = tuple(x for x in os.getenv("SIM_DUTY_ASSETS", "PMP-07").split(",") if x)
    fleet = Fleet(ids, horizon_s=48 * 3600, fault_rate=args.fault_rate, seed=args.seed, duty_assets=duty)
    control_server(fleet, args.control_port, os.getenv("SIM_CONTROL_TOKEN", ""))
    log.info("streaming %d assets to %s", len(ids), args.ingest_url)
    verify = os.getenv("SSL_CERT_FILE") or True
    asyncio.run(stream(fleet, args.ingest_url, secret, verify))


if __name__ == "__main__":
    main()
