"""Streaming fusion engine: raw readings in -> window results + baseline alarms out.

Identical maths to the batch pipeline (shared windowing / models / policy modules);
``tests/test_streaming.py`` asserts streaming == batch on the same data.
"""
from __future__ import annotations

import threading
import time
from collections import deque
from dataclasses import dataclass, field

import numpy as np

from uc34sim.fleet import AssetProfile

from .models import MODES, SENSORS, SETTLE_WINDOWS, HealthSmoother, ModelBundle, anomaly_matrix
from .policy import StreamingBaseline
from .windowing import FIELD_INDEX, WINDOW_S, AssetStream


@dataclass
class EngineStats:
    readings: int = 0
    windows: int = 0
    late_dropped: int = 0
    baseline_alarms: int = 0
    anomalous_windows: int = 0
    started: float = field(default_factory=time.time)
    last_window_proc_ms: float = 0.0


class FusionEngine:
    def __init__(self, bundle: ModelBundle, allowed_lateness: float = 1.0):
        self.bundle = bundle
        self.allowed_lateness = allowed_lateness
        self.streams: dict[str, AssetStream] = {}
        self.mode_hist: dict[str, deque] = {}
        self.mode_run: dict[str, tuple[int, int]] = {}  # asset -> (mode, windows since change)
        self.baselines: dict[str, StreamingBaseline] = {}
        self.health = HealthSmoother()
        self.stats = EngineStats()
        self.latest: dict[str, dict] = {}
        self.lock = threading.Lock()

    def swap_bundle(self, bundle: ModelBundle) -> None:
        with self.lock:
            self.bundle = bundle

    def _stream(self, asset_id: str) -> AssetStream:
        s = self.streams.get(asset_id)
        if s is None:
            s = self.streams[asset_id] = AssetStream(asset_id, self.allowed_lateness)
            self.mode_hist[asset_id] = deque(maxlen=WINDOW_S + 1)  # same rule as policy.transition_guard
            limits = AssetProfile.for_asset(asset_id).threshold_limits() if asset_id[:3] in ("PMP", "MOB") else {}
            self.baselines[asset_id] = StreamingBaseline(limits, FIELD_INDEX)
        return s

    def ingest(self, asset_id: str, readings: list[tuple[str, float, float]]) -> None:
        """readings: (sensor, event_ts_seconds, value)."""
        s = self._stream(asset_id)
        before = s.late_dropped
        for sensor, ts, v in readings:
            s.add(sensor, ts, v)
        self.stats.readings += len(readings)
        self.stats.late_dropped += s.late_dropped - before

    def flush(self, asset_id: str, now_event_time: float | None = None) -> tuple[list[dict], list[dict]]:
        """Close due windows for one asset. Returns (window_results, baseline_alarms)."""
        s = self._stream(asset_id)
        results, alarms = [], []
        for t_end, win, row in s.advance(now_event_time):
            t0 = time.perf_counter()
            results.append(self._score(asset_id, t_end, win))
            for a in self.baselines[asset_id].step(float(t_end), row):
                alarms.append({"assetId": asset_id, **a})
            self.stats.last_window_proc_ms = (time.perf_counter() - t0) * 1000
        self.stats.windows += len(results)
        self.stats.baseline_alarms += len(alarms)
        return results, alarms

    def _score(self, asset_id: str, t_end: int, win: np.ndarray) -> dict:
        with self.lock:
            b = self.bundle
        W = win[None, :]
        mode, conf = b.mode.predict(W)
        m = int(mode[0])
        hist = self.mode_hist[asset_id]
        hist.append(m)
        stable = len(hist) == hist.maxlen and len(set(hist)) == 1
        prev_m, run = self.mode_run.get(asset_id, (m, -1))
        run = run + 1 if prev_m == m else 0
        self.mode_run[asset_id] = (m, run)
        settled = run >= SETTLE_WINDOWS
        X = anomaly_matrix(W)
        ratio, shares = b.anomaly.score(asset_id, mode, X, np.array([settled]))
        r = float(ratio[0]) if stable else 0.0
        anomalous = bool(stable and r > 1.0)
        hi = self.health.update(asset_id, r)
        if anomalous:
            self.stats.anomalous_windows += 1
        contrib = {SENSORS[i]: round(float(shares[0, i]), 4) for i in range(len(SENSORS))}
        res = {
            "assetId": asset_id,
            "windowEnd": int(t_end * 1000),
            "mode": MODES[m],
            "modeConfidence": round(float(conf[0]), 3),
            "modeStable": stable,
            "thermallySettled": settled,
            "scoreRatio": round(r, 4),
            "anomalous": anomalous,
            "healthIndex": round(hi, 2),
            "contributions": contrib,
            "sensors": {
                "vibration": _r(win[FIELD_INDEX["vib_rms"]]),
                "current": _r(win[FIELD_INDEX["cur_mean"]]),
                "pressure": _r(win[FIELD_INDEX["pres_mean"]]),
                "temperature": _r(win[FIELD_INDEX["temp"]]),
                "speed": _r(win[FIELD_INDEX["speed"]]),
            },
            "modelVersion": b.version,
            "processedAt": int(time.time() * 1000),
        }
        self.latest[asset_id] = res
        return res


def _r(v: float) -> float | None:
    return None if v is None or np.isnan(v) else round(float(v), 3)
