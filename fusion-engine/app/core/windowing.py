"""DOM-02 · Alignment & windowing (FR-002).

Multi-rate streams are aligned on a common 1-second event-time grid:

* every sample with event time ``ts`` in ``(t-1, t]`` falls in **bucket t**;
* each bucket is reduced to per-sensor statistics (the *resampling* step);
* a feature **window ending at t** is the robust (median) aggregate of buckets
  ``t-W+1 .. t``, i.e. it covers ``(t-W, t]``.

Leakage guarantees
------------------
* A window ending at *t* only ever reads samples with ``ts <= t`` (no future data).
* In streaming, bucket *t* is closed only when the watermark
  (max event time seen - allowed lateness) has passed *t*; samples arriving for an
  already closed bucket are **dropped and counted**, never back-filled into a
  window that has already been emitted.
* Model fitting (scalers, covariances, classifier) uses only training time ranges;
  evaluation uses later, disjoint time ranges (see ``evaluation.py``).

The *same* ``bucket_stats`` function is used for batch (training / evaluation)
and streaming (live) paths, so features are identical in both.
"""
from __future__ import annotations

from collections import deque
from dataclasses import dataclass, field

import numpy as np

WINDOW_S = 10
BUCKET_FIELDS = ["vib_rms", "vib_kurt", "cur_mean", "cur_std", "pres_mean", "pres_std", "temp", "speed"]
FIELD_INDEX = {f: i for i, f in enumerate(BUCKET_FIELDS)}
SENSORS_USED = ("vibration", "current", "pressure", "temperature", "speed")


def _grouped_moments(idx: np.ndarray, v: np.ndarray, n: int):
    cnt = np.bincount(idx, minlength=n).astype(float)
    s1 = np.bincount(idx, weights=v, minlength=n)
    s2 = np.bincount(idx, weights=v * v, minlength=n)
    with np.errstate(invalid="ignore", divide="ignore"):
        mean = s1 / cnt
        var = np.maximum(s2 / cnt - mean ** 2, 0.0)
    return cnt, s1, s2, mean, var


def bucket_stats(signals: dict[str, tuple[np.ndarray, np.ndarray]], t_first_end: float, n: int) -> np.ndarray:
    """Reduce raw samples into ``n`` one-second buckets ending at t_first_end, t_first_end+1, ...

    Returns an array (n, len(BUCKET_FIELDS)); missing data -> NaN.
    """
    out = np.full((n, len(BUCKET_FIELDS)), np.nan)

    def index(ts: np.ndarray):
        # bucket k covers (t_first_end + k - 1, t_first_end + k]
        k = np.ceil(np.round(ts - t_first_end, 6)).astype(np.int64)
        ok = (k >= 0) & (k < n)
        return k[ok], ok

    if "vibration" in signals:
        ts, v = signals["vibration"]
        k, ok = index(ts)
        x = v[ok]
        cnt, s1, s2, mean, var = _grouped_moments(k, x, n)
        s4 = np.bincount(k, weights=x ** 4, minlength=n)
        s3 = np.bincount(k, weights=x ** 3, minlength=n)
        with np.errstate(invalid="ignore", divide="ignore"):
            m4 = s4 / cnt - 4 * mean * s3 / cnt + 6 * mean ** 2 * s2 / cnt - 3 * mean ** 4
            kurt = m4 / np.maximum(var, 1e-12) ** 2
            out[:, 0] = np.sqrt(s2 / cnt)
            out[:, 1] = np.where(cnt >= 10, kurt, np.nan)
    if "current" in signals:
        ts, v = signals["current"]
        k, ok = index(ts)
        cnt, _, _, mean, var = _grouped_moments(k, v[ok], n)
        out[:, 2] = mean
        out[:, 3] = np.where(cnt >= 3, np.sqrt(var), np.nan)
    if "pressure" in signals:
        ts, v = signals["pressure"]
        k, ok = index(ts)
        cnt, _, _, mean, var = _grouped_moments(k, v[ok], n)
        out[:, 4] = mean
        out[:, 5] = np.where(cnt >= 3, np.sqrt(var), np.nan)
    for name, col in (("temperature", 6), ("speed", 7)):
        if name in signals:
            ts, v = signals[name]
            k, ok = index(ts)
            _, _, _, mean, _ = _grouped_moments(k, v[ok], n)
            out[:, col] = mean
    return out


def windows_from_buckets(buckets: np.ndarray, window: int = WINDOW_S) -> np.ndarray:
    """Batch: row i of the result = window ending at bucket i (needs i >= window-1; earlier rows NaN)."""
    n, f = buckets.shape
    res = np.full((n, f), np.nan)
    if n >= window:
        view = np.lib.stride_tricks.sliding_window_view(buckets, window, axis=0)  # (n-w+1, f, w)
        with np.errstate(all="ignore"):
            import warnings
            with warnings.catch_warnings():
                warnings.simplefilter("ignore", RuntimeWarning)
                res[window - 1:] = np.nanmedian(view, axis=2)
    return res


def window_from_rows(rows: list[np.ndarray]) -> np.ndarray:
    """Streaming: median of the last W bucket rows (same maths as ``windows_from_buckets``)."""
    import warnings
    with warnings.catch_warnings():
        warnings.simplefilter("ignore", RuntimeWarning)
        return np.nanmedian(np.vstack(rows), axis=0)


@dataclass
class AssetStream:
    """Per-asset streaming aligner with an event-time watermark."""
    asset_id: str
    allowed_lateness: float = 1.0
    window: int = WINDOW_S
    pending: dict[int, dict[str, list[tuple[float, float]]]] = field(default_factory=dict)
    rows: deque = field(default_factory=lambda: deque(maxlen=WINDOW_S))
    last_closed: int | None = None
    max_ts: float = float("-inf")
    late_dropped: int = 0
    accepted: int = 0

    def add(self, sensor: str, ts: float, value: float) -> None:
        if sensor not in SENSORS_USED:
            return
        b = int(np.ceil(round(ts, 6)))
        if self.last_closed is not None and b <= self.last_closed:
            self.late_dropped += 1
            return
        self.pending.setdefault(b, {}).setdefault(sensor, []).append((ts, value))
        self.accepted += 1
        if ts > self.max_ts:
            self.max_ts = ts

    def advance(self, now_event_time: float | None = None) -> list[tuple[int, np.ndarray, np.ndarray]]:
        """Close every bucket whose end <= watermark; return [(t_end, window_features, bucket_row)]."""
        ref = self.max_ts if now_event_time is None else max(self.max_ts, now_event_time)
        if ref == float("-inf"):
            return []
        watermark = ref - self.allowed_lateness
        closable = int(np.floor(watermark))
        if self.last_closed is None:
            if not self.pending:
                return []
            self.last_closed = min(self.pending) - 1
        out = []
        for b in range(self.last_closed + 1, closable + 1):
            data = self.pending.pop(b, {})
            sig = {s: (np.array([p[0] for p in pts]), np.array([p[1] for p in pts])) for s, pts in data.items()}
            row = bucket_stats(sig, float(b), 1)[0]
            self.rows.append(row)
            self.last_closed = b
            if len(self.rows) == self.window:
                out.append((b, window_from_rows(list(self.rows)), row))
        return out
