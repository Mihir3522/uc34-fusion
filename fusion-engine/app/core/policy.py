"""Alert policy (reference implementation) and the threshold baseline.

The production alert lifecycle lives in Java (equipment-api ``AlertPolicy``); this is
the same algorithm, used by the offline evaluation harness so the KPIs measured
offline match what the live system does. Parameters are shared via env / config:

    K-of-N persistence     : open when >= K of the last N windows are anomalous
    transition guard       : windows whose last W modes are not identical are never anomalous
    clear                  : an episode clears after CLEAR_S consecutive normal windows
    grouping / dedup       : while an alert is active, further anomalous windows only
                             update it (occurrences++, drivers merged)
    cooldown suppression   : a new episode on the same asset within COOLDOWN_S after the
                             previous one cleared re-opens that alert instead of creating
                             a new one (counted as 'reopened', not as a new alarm)
"""
from __future__ import annotations

from collections import deque
from dataclasses import dataclass, field

import numpy as np

K, N = 3, 5
CLEAR_S = 120
COOLDOWN_S = 600


@dataclass
class PolicyEvent:
    kind: str           # "created" | "reopened" | "updated" | "cleared"
    t: float
    alert_no: int


@dataclass
class AssetPolicy:
    k: int = K
    n: int = N
    clear_s: int = CLEAR_S
    cooldown_s: int = COOLDOWN_S
    flags: deque = field(default_factory=lambda: deque(maxlen=N))
    active: bool = False
    alert_no: int = 0
    normal_run: int = 0
    cleared_at: float | None = None

    def step(self, t: float, anomalous: bool) -> PolicyEvent | None:
        self.flags.append(bool(anomalous))
        if self.active:
            if anomalous:
                self.normal_run = 0
                return PolicyEvent("updated", t, self.alert_no)
            self.normal_run += 1
            if self.normal_run >= self.clear_s:
                self.active = False
                self.cleared_at = t
                return PolicyEvent("cleared", t, self.alert_no)
            return None
        if sum(self.flags) >= self.k:
            self.active = True
            self.normal_run = 0
            if self.cleared_at is not None and t - self.cleared_at <= self.cooldown_s:
                return PolicyEvent("reopened", t, self.alert_no)
            self.alert_no += 1
            return PolicyEvent("created", t, self.alert_no)
        return None


def transition_guard(modes: np.ndarray, window: int = 10) -> np.ndarray:
    """True where the mode has been constant for the last `window` windows."""
    n = len(modes)
    ok = np.zeros(n, bool)
    if n == 0:
        return ok
    change = np.r_[True, modes[1:] != modes[:-1]]
    last_change = np.maximum.accumulate(np.where(change, np.arange(n), 0))
    ok = (np.arange(n) - last_change) >= window
    return ok


# ----------------------------------------------------------------------------- baseline
BASELINE_FIELD = {"vibration": "vib_rms", "current": "cur_mean", "pressure": "pres_mean", "temperature": "temp"}


def baseline_alarms(times: np.ndarray, buckets: np.ndarray, limits: dict[str, tuple[str, float]],
                    field_index: dict[str, int], debounce_s: int = 0, rearm_s: int = 0) -> list[dict]:
    """Fixed-threshold alarms on 1-s values (today's method, no mode awareness).

    debounce_s=0, rearm_s=0 -> plain rising-edge alarms (the measured 'today' baseline).
    debounce_s>0            -> value must stay over the limit for debounce_s seconds.
    rearm_s>0               -> after an alarm, the sensor must stay normal rearm_s seconds before re-alarming.
    """
    out = []
    for sensor, (direction, lim) in limits.items():
        v = buckets[:, field_index[BASELINE_FIELD[sensor]]]
        with np.errstate(invalid="ignore"):
            over = (v > lim) if direction == "HIGH" else (v < lim)
        over = np.nan_to_num(over, nan=False).astype(bool)
        if debounce_s == 0 and rearm_s == 0:
            idx = np.flatnonzero(over & ~np.r_[False, over[:-1]])
        else:
            idx = []
            run = 0
            normal = 10 ** 9
            armed = True
            for i, o in enumerate(over):
                run = run + 1 if o else 0
                normal = 0 if o else normal + 1
                if not armed and normal >= rearm_s:
                    armed = True
                if armed and run >= max(1, debounce_s):
                    idx.append(i)
                    armed = False
        for e in idx:
            out.append({"t": float(times[e]), "sensor": sensor, "value": float(v[e]), "limit": lim,
                        "direction": direction})
    return out


class StreamingBaseline:
    def __init__(self, limits: dict[str, tuple[str, float]], field_index: dict[str, int]):
        self.limits = limits
        self.fi = field_index
        self.state: dict[str, bool] = {}

    def step(self, t: float, bucket_row: np.ndarray) -> list[dict]:
        out = []
        for sensor, (direction, lim) in self.limits.items():
            v = bucket_row[self.fi[BASELINE_FIELD[sensor]]]
            if np.isnan(v):
                continue
            over = v > lim if direction == "HIGH" else v < lim
            if over and not self.state.get(sensor, False):
                out.append({"t": t, "sensor": sensor, "value": float(v), "limit": lim, "direction": direction})
            self.state[sensor] = bool(over)
        return out
