"""Streaming path == batch path on the same samples (DOM-02 consistency, no train/serve skew)."""
import numpy as np

from uc34sim.fleet import build_timeline, render

from app.core.engine import FusionEngine
from app.core.pipeline import T0, AssetData, score_asset
from app.core.windowing import WINDOW_S, bucket_stats, windows_from_buckets


def test_streaming_matches_batch(small_fleet):
    bundle = small_fleet[0]
    asset, n, t0 = "PMP-01", 900, T0 + 10 * 3600
    tl = build_timeline(asset, t0, n, seed=7, faults=True)
    sig = render(tl, 0, n, 7)
    buckets = bucket_stats(sig, t0 + 1, n)
    win = windows_from_buckets(buckets)
    v = np.arange(n) >= WINDOW_S - 1
    d = AssetData(asset, (t0 + np.arange(1, n + 1))[v], buckets[v], win[v], tl.mode[v].astype(int), [])
    batch = score_asset(bundle, d)

    eng = FusionEngine(bundle, allowed_lateness=1.0)
    out = []
    for sec in range(n):
        lo, hi = t0 + sec, t0 + sec + 1
        rd = []
        for s, (ts, vals) in sig.items():
            m = (ts > lo) & (ts <= hi)
            rd += [(s, float(t), float(x)) for t, x in zip(ts[m], vals[m])]
        eng.ingest(asset, rd)
        res, _ = eng.flush(asset)
        out += res
    res, _ = eng.flush(asset, now_event_time=t0 + n + 1)
    out += res
    assert len(out) == len(batch.times)
    sr = np.array([o["scoreRatio"] for o in out])
    sa = np.array([o["anomalous"] for o in out])
    br = np.where(batch.anomalous | (sr > 0), batch.ratio, 0)
    assert np.array_equal(sa, batch.anomalous)
    assert np.allclose(sr[sr > 0], br[sr > 0], atol=1e-3)
    sh = np.array([o["healthIndex"] for o in out])
    assert np.allclose(sh, batch.health, atol=0.05)
