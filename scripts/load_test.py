"""FR-001 load test: pushes telemetry through the gateway at a target rate and reports accepted readings/s.

    DEVICE_BOOTSTRAP_SECRET=... python scripts/load_test.py --url http://<host>:9080/ingest/v1 --rate 3000 --seconds 30

Readings carry timestamps from 2 minutes ago so the fusion engine drops them as late data (counted in
fusion_late_readings_total) and the live health indices are not disturbed.
"""
import argparse
import asyncio
import hashlib
import hmac
import json
import os
import random
import time

import httpx


async def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--url", required=True)
    ap.add_argument("--rate", type=int, default=2000, help="readings per second")
    ap.add_argument("--seconds", type=int, default=30)
    ap.add_argument("--batch", type=int, default=100)
    a = ap.parse_args()
    secret = os.environ["DEVICE_BOOTSTRAP_SECRET"]
    assets = [f"PMP-{i:02d}" for i in range(1, 11)] + [f"MOB-{i:02d}" for i in range(1, 11)]
    keys = {x: hmac.new(secret.encode(), f"dev-{x}".encode(), hashlib.sha256).hexdigest() for x in assets}
    sent = ok = 0
    lat = []
    async with httpx.AsyncClient(timeout=10, limits=httpx.Limits(max_connections=64)) as c:
        t_end = time.time() + a.seconds
        while time.time() < t_end:
            t0 = time.time()
            n_batches = a.rate // a.batch
            reqs = []
            for i in range(n_batches):
                asset = assets[i % len(assets)]
                ts = int((time.time() - 120) * 1000)
                body = {"assetId": asset, "readings": [{"sensor": "vibration", "ts": ts + j, "value": random.gauss(2, .5)}
                                                       for j in range(a.batch)]}
                reqs.append(c.post(f"{a.url}/telemetry", content=json.dumps(body),
                                   headers={"X-Device-Id": f"dev-{asset}", "X-Api-Key": keys[asset],
                                            "Content-Type": "application/json"}))
            s = time.time()
            res = await asyncio.gather(*reqs, return_exceptions=True)
            lat.append(time.time() - s)
            sent += n_batches * a.batch
            ok += sum(a.batch for r in res if not isinstance(r, Exception) and r.status_code == 202)
            await asyncio.sleep(max(0, 1 - (time.time() - t0)))
    lat.sort()
    print(json.dumps({"targetRate": a.rate, "seconds": a.seconds, "sent": sent, "accepted": ok,
                      "acceptedPerSecond": round(ok / a.seconds, 1),
                      "p95BatchRoundTripS": round(lat[int(0.95 * (len(lat) - 1))], 3)}, indent=1))


if __name__ == "__main__":
    asyncio.run(main())
