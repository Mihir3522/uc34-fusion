"""Deterministic multi-rate fleet simulator (synthetic data only — no live client data).

Each asset is a pump: either an industrial skid (PMP-xx: idle <-> load) or a
truck-mounted mobile unit (MOB-xx: transit -> idle -> load -> idle -> transit).

The simulator first builds a per-second *state timeline* (mode, fault factors,
temperature), then expands it to sample-level signals at each sensor's native rate:

    vibration 50 Hz | current 10 Hz | pressure 5 Hz | temperature 1 Hz | speed 1 Hz | gps 1 Hz

It also injects:
  * labelled faults (bearing_wear, cavitation, motor_overload) — ground truth for evaluation,
  * unlabelled *normal* nuisance transients (motor inrush, pressure surge on stop,
    road bumps, single-sample glitches) that trip fixed thresholds but are not faults.
"""
from __future__ import annotations

import hashlib
from dataclasses import dataclass, field

import numpy as np

SENSOR_RATES: dict[str, int] = {
    "vibration": 50,
    "current": 10,
    "pressure": 5,
    "temperature": 1,
    "speed": 1,
    "gps_lat": 1,
    "gps_lon": 1,
}
MODES = ("idle", "load", "transit")
MODE_ID = {m: i for i, m in enumerate(MODES)}
FAULT_TYPES = ("bearing_wear", "cavitation", "motor_overload")


def asset_ids(n_skids: int = 10, n_mobile: int = 10) -> list[str]:
    return [f"PMP-{i:02d}" for i in range(1, n_skids + 1)] + [f"MOB-{i:02d}" for i in range(1, n_mobile + 1)]


def _seed(*parts: object) -> int:
    h = hashlib.sha256("|".join(map(str, parts)).encode()).digest()
    return int.from_bytes(h[:8], "little")


@dataclass(frozen=True)
class AssetProfile:
    asset_id: str
    mobile: bool
    vib_idle: float
    vib_load: float
    vib_transit: float
    cur_idle: float
    cur_load: float
    pres_load: float
    temp_ambient: float
    temp_rise_load: float
    temp_rise_idle: float
    tau_s: float
    lat0: float
    lon0: float

    @property
    def rated_current(self) -> float:
        return self.cur_load

    @staticmethod
    def for_asset(asset_id: str, fleet_seed: int = 34) -> "AssetProfile":
        r = np.random.default_rng(_seed("profile", asset_id, fleet_seed))
        mobile = asset_id.startswith("MOB")
        return AssetProfile(
            asset_id=asset_id,
            mobile=mobile,
            vib_idle=float(r.uniform(0.5, 0.8)),
            vib_load=float(r.uniform(2.0, 2.8)),
            vib_transit=float(r.uniform(2.6, 3.4)),
            cur_idle=float(r.uniform(2.0, 4.0)),
            cur_load=float(r.uniform(38.0, 60.0)),
            pres_load=float(r.uniform(5.0, 7.5)),
            temp_ambient=float(r.uniform(28.0, 34.0)),
            temp_rise_load=float(r.uniform(20.0, 28.0)),
            temp_rise_idle=float(r.uniform(4.0, 8.0)),
            tau_s=float(r.uniform(150.0, 240.0)),
            lat0=float(23.0 + r.uniform(-0.3, 0.3)),
            lon0=float(72.6 + r.uniform(-0.3, 0.3)),
        )

    def threshold_limits(self) -> dict[str, tuple[str, float]]:
        """'Today' fixed per-sensor alarm limits, set the way a site engineer would."""
        return {
            "vibration": ("HIGH", 4.5),                       # ISO 10816 zone C boundary (mm/s RMS)
            "current": ("HIGH", round(1.15 * self.cur_load, 1)),
            "pressure": ("HIGH", round(1.25 * self.pres_load, 2)),
            "temperature": ("HIGH", round(self.temp_ambient + self.temp_rise_load + 6.0, 1)),
        }


@dataclass
class FaultEvent:
    asset_id: str
    fault_type: str
    start: float  # epoch seconds
    end: float
    severity: float

    def to_dict(self) -> dict:
        return {"assetId": self.asset_id, "faultType": self.fault_type, "start": self.start,
                "end": self.end, "severity": round(self.severity, 3)}


@dataclass
class Timeline:
    """Per-second state; index i covers (t0+i, t0+i+1]; the sample bucket ends at t0+i+1."""
    profile: AssetProfile
    t0: float
    mode: np.ndarray                      # int8 (true operating mode)
    speed: np.ndarray                     # km/h
    vib_level: np.ndarray                 # target RMS
    cur_level: np.ndarray
    pres_level: np.ndarray
    temp: np.ndarray
    vib_impulse: np.ndarray               # bearing impulsiveness 0..1
    pres_ripple: np.ndarray               # pressure noise multiplier
    cur_ripple: np.ndarray
    faults: list[FaultEvent] = field(default_factory=list)
    _dist: np.ndarray | None = None
    _since: np.ndarray | None = None

    @property
    def n(self) -> int:
        return len(self.mode)

    def since_change(self) -> np.ndarray:
        """Seconds since the mode last changed (0 in the first second of a new mode)."""
        if self._since is None:
            n = self.n
            change = np.r_[True, self.mode[1:] != self.mode[:-1]]
            last = np.maximum.accumulate(np.where(change, np.arange(n), 0))
            self._since = np.arange(n) - last
        return self._since

    def prev_mode(self) -> np.ndarray:
        """Mode before the current segment started."""
        n = self.n
        change = np.r_[True, self.mode[1:] != self.mode[:-1]]
        starts = np.flatnonzero(change)
        prev_at_start = np.r_[self.mode[0], self.mode[starts[1:] - 1]]
        seg = np.cumsum(change) - 1
        return prev_at_start[seg][:n]

    def distance_deg(self) -> np.ndarray:
        if self._dist is None:
            self._dist = np.cumsum(self.speed) / 3600 / 111.0
        return self._dist


def _mode_schedule(profile: AssetProfile, n: int, rng: np.random.Generator) -> np.ndarray:
    seg_modes: list[int] = []
    seg_lens: list[int] = []
    total = 0
    if profile.mobile:
        cycle = [("transit", 600, 2400), ("idle", 120, 300), ("load", 1200, 2700), ("idle", 120, 300)]
    else:
        cycle = [("idle", 300, 1200), ("load", 1200, 3600)]
    k = int(rng.integers(0, len(cycle)))
    while total < n:
        name, lo, hi = cycle[k % len(cycle)]
        ln = int(rng.integers(lo, hi))
        seg_modes.append(MODE_ID[name])
        seg_lens.append(ln)
        total += ln
        k += 1
    return np.repeat(np.array(seg_modes, dtype=np.int8), seg_lens)[:n]


def build_timeline(asset_id: str, t0: float, duration_s: int, seed: int, faults: bool,
                   fault_rate_per_hour: float = 0.35, fleet_seed: int = 34, continuous_duty: bool = False) -> Timeline:
    """continuous_duty=True pins the asset to LOAD (a duty pump that runs all shift) — used for the demo asset."""
    p = AssetProfile.for_asset(asset_id, fleet_seed)
    rng = np.random.default_rng(_seed("timeline", asset_id, seed))
    n = int(duration_s)
    plan = _mode_schedule(p, n, rng)  # pump plan: transit / idle / load
    if continuous_duty:
        plan[:] = MODE_ID["load"]

    # Speed: transit segments get a smooth random speed profile with traffic stops.
    speed = np.zeros(n)
    is_tr = plan == MODE_ID["transit"]
    if is_tr.any():
        walk = np.cumsum(rng.normal(0, 1.2, n))
        walk = walk - np.convolve(walk, np.ones(301) / 301, mode="same")
        sp = np.clip(45 + walk * 2.0, 15, 85)
        stops = rng.random(n) < 1 / 400
        stop_mask = np.zeros(n, bool)
        for s in np.flatnonzero(stops):
            stop_mask[s:s + int(rng.integers(20, 60))] = True
        sp[stop_mask] = 0.0
        speed = np.where(is_tr, sp, 0.0)
        # ramp speed up/down smoothly
        speed = np.convolve(speed, np.ones(8) / 8, mode="same")
        speed[~is_tr] = 0.0
    # True mode = physical state (stopped vehicle with pump off == idle)
    mode = plan.copy()
    mode[(plan == MODE_ID["transit"]) & (speed < 2.0)] = MODE_ID["idle"]

    vib = np.choose(mode, [p.vib_idle, p.vib_load, p.vib_transit]).astype(float)
    # road-induced vibration grows with speed from the idle level (pump off in transit)
    tr_vib = p.vib_idle + (p.vib_transit - p.vib_idle) * np.clip(speed / 45.0, 0, 1.2)
    vib = np.where(mode == MODE_ID["transit"], tr_vib, vib)
    cur = np.choose(mode, [p.cur_idle, p.cur_load, p.cur_idle]).astype(float)
    pres = np.choose(mode, [0.2, p.pres_load, 0.1]).astype(float)
    # slow, normal process drift during load (demand changes)
    drift = np.convolve(rng.normal(0, 1, n), np.ones(600) / 600, mode="same") * 6
    load = mode == MODE_ID["load"]
    cur = np.where(load, cur * (1 + 0.04 * drift), cur)
    pres = np.where(load, pres * (1 + 0.03 * drift), pres)

    vib_imp = np.zeros(n)
    pres_rip = np.ones(n)
    cur_rip = np.ones(n)
    temp_extra = np.zeros(n)
    events: list[FaultEvent] = []

    if faults:
        # Inject faults inside load segments (>= 90 s after start, >= 60 s before end).
        load_idx = np.flatnonzero(load)
        hours = n / 3600
        n_f = rng.poisson(fault_rate_per_hour * hours)
        starts = np.sort(rng.choice(load_idx, size=min(n_f, len(load_idx)), replace=False)) if len(load_idx) else []
        last_end = -10_000
        for s in starts:
            s = int(s)
            # find enclosing load segment
            a = s
            while a > 0 and load[a - 1]:
                a -= 1
            b = s
            while b < n - 1 and load[b + 1]:
                b += 1
            s = max(s, a + 90)
            dur = int(rng.integers(300, 900))
            e = min(s + dur, b - 60)
            if e - s < 240 or s < last_end + 1800:
                continue
            ft = FAULT_TYPES[int(rng.integers(0, len(FAULT_TYPES)))]
            sev = float(rng.uniform(0.6, 1.0))
            _apply_fault(ft, sev, s, e, vib, cur, pres, vib_imp, pres_rip, cur_rip, temp_extra)
            events.append(FaultEvent(asset_id, ft, t0 + s, t0 + e, sev))
            last_end = e

    # Temperature: first-order lag towards mode target (+ fault heat).
    target = p.temp_ambient + np.choose(mode, [p.temp_rise_idle, p.temp_rise_load, p.temp_rise_idle * 0.8])
    target = target + np.where(load, 1.5 * drift, 0.0) + temp_extra
    temp = np.empty(n)
    x = target[0]
    a = 1.0 / p.tau_s
    for i in range(n):
        x += a * (target[i] - x)
        temp[i] = x

    return Timeline(p, t0, mode, speed, vib, cur, pres, temp, vib_imp, pres_rip, cur_rip, events)


def _ramp(n: int, frac: float = 0.4) -> np.ndarray:
    k = max(1, int(n * frac))
    r = np.ones(n)
    r[:k] = np.linspace(0.15, 1.0, k)
    return r


def _apply_fault(ft, sev, s, e, vib, cur, pres, vib_imp, pres_rip, cur_rip, temp_extra):
    r = _ramp(e - s)
    if ft == "bearing_wear":
        vib[s:e] *= 1 + 0.55 * sev * r
        vib_imp[s:e] = 0.7 * sev * r
        temp_extra[s:e] += 9.0 * sev * r
    elif ft == "cavitation":
        pres[s:e] *= 1 - 0.12 * sev * r
        pres_rip[s:e] = 1 + 3.0 * sev * r
        vib[s:e] *= 1 + 0.25 * sev * r
        cur_rip[s:e] = 1 + 1.5 * sev * r
    elif ft == "motor_overload":
        cur[s:e] *= 1 + 0.10 * sev * r
        temp_extra[s:e] += 7.0 * sev * r
        vib[s:e] *= 1 + 0.08 * sev * r


def inject_fault(tl: Timeline, fault_type: str, start_idx: int, duration_s: int, severity: float = 0.9) -> FaultEvent:
    """On-demand injection for the live demo; forces load mode around the fault and recomputes temperature."""
    p = tl.profile
    s, e = start_idx, min(tl.n - 1, start_idx + duration_s)
    pre = max(0, s - 90)
    if (tl.mode[pre:e + 60] == MODE_ID["load"]).all():
        pre = s
    tl._dist = None
    tl._since = None
    tl.mode[pre:e + 60] = MODE_ID["load"]
    tl.speed[pre:e + 60] = 0.0
    tl.vib_level[pre:e + 60] = p.vib_load
    tl.cur_level[pre:e + 60] = p.cur_load
    tl.pres_level[pre:e + 60] = p.pres_load
    temp_extra = np.zeros(tl.n)
    _apply_fault(fault_type, severity, s, e, tl.vib_level, tl.cur_level, tl.pres_level,
                 tl.vib_impulse, tl.pres_ripple, tl.cur_ripple, temp_extra)
    target = p.temp_ambient + np.choose(tl.mode, [p.temp_rise_idle, p.temp_rise_load, p.temp_rise_idle * 0.8]) + temp_extra
    a = 1.0 / p.tau_s
    x = tl.temp[pre]
    for i in range(pre, tl.n):
        x += a * (target[i] - x)
        tl.temp[i] = x
    ev = FaultEvent(p.asset_id, fault_type, tl.t0 + s, tl.t0 + e, severity)
    tl.faults.append(ev)
    tl._dist = None
    return ev


def render(tl: Timeline, i0: int, i1: int, seed: int) -> dict[str, tuple[np.ndarray, np.ndarray]]:
    """Expand seconds [i0, i1) of the timeline into sample-level signals.

    Returns sensor -> (timestamps in epoch seconds, values). Sample j of second i has
    timestamp t0 + i + (j+1)/rate, so it belongs to the bucket that ends at t0+i+1.
    """
    rng = np.random.default_rng(_seed("render", tl.profile.asset_id, seed, i0))
    p = tl.profile
    sec = np.arange(i0, i1)
    nsec = len(sec)
    out: dict[str, tuple[np.ndarray, np.ndarray]] = {}
    mode = tl.mode[i0:i1]
    load = mode == MODE_ID["load"]

    def ts_for(rate: int) -> np.ndarray:
        return (tl.t0 + sec[:, None] + (np.arange(1, rate + 1)[None, :] / rate)).ravel()

    # vibration 50 Hz: rotating component + broadband noise + bearing impulses + road bumps
    r = 50
    lvl = np.repeat(tl.vib_level[i0:i1], r)
    ph = rng.uniform(0, 2 * np.pi)
    tt = ts_for(r)
    base = np.sqrt(2) * np.sin(2 * np.pi * 24.7 * tt + ph) * 0.8 + rng.normal(0, 0.6, nsec * r)
    imp = np.repeat(tl.vib_impulse[i0:i1], r)
    impulses = (rng.random(nsec * r) < 0.04 * imp) * rng.normal(0, 4.0, nsec * r)
    v = lvl * (base + impulses) * rng.normal(1.0, 0.03, nsec * r)
    tr = np.repeat(mode == MODE_ID["transit"], r)
    bumps = (rng.random(nsec) < 1 / 90) & (mode == MODE_ID["transit"])
    for b in np.flatnonzero(bumps):
        j = b * r + int(rng.integers(0, r - 15))
        v[j:j + 15] += rng.normal(0, 6.0 * p.vib_transit, 15)
    out["vibration"] = (tt, v * np.where(tr, 1.0, 1.0))

    # current 10 Hz with motor inrush on load start
    r = 10
    c = np.repeat(tl.cur_level[i0:i1], r) * (1 + rng.normal(0, 0.015, nsec * r) * np.repeat(tl.cur_ripple[i0:i1], r))
    since = tl.since_change()[i0:i1]
    prevm = tl.prev_mode()[i0:i1]
    k = np.repeat(since, r) * r + np.tile(np.arange(r), nsec)
    inrush = np.repeat(load & (prevm != MODE_ID["load"]), r) & (k < 40)
    c = np.where(inrush, c * (1 + 1.6 * np.exp(-k / 12)), c)
    out["current"] = (ts_for(r), c)

    # pressure 5 Hz with surge (water hammer) on stop
    r = 5
    ripple = np.repeat(tl.pres_ripple[i0:i1], r) * np.repeat(np.where(load, 1, 0.3), r)
    pr = np.repeat(tl.pres_level[i0:i1], r) + rng.normal(0, 0.03, nsec * r) * ripple
    k = np.repeat(since, r) * r + np.tile(np.arange(r), nsec)
    surge = np.repeat((~load) & (prevm == MODE_ID["load"]), r) & (k < 8)
    pr = np.where(surge, pr + p.pres_load * 0.45 * np.exp(-k / 3), pr)
    out["pressure"] = (ts_for(r), pr)

    out["temperature"] = (ts_for(1), tl.temp[i0:i1] + rng.normal(0, 0.15, nsec))
    out["speed"] = (ts_for(1), tl.speed[i0:i1] + np.where(tl.speed[i0:i1] > 0, rng.normal(0, 0.5, nsec), 0))
    dist = tl.distance_deg()
    out["gps_lat"] = (ts_for(1), p.lat0 + dist[i0:i1] * 0.6)
    out["gps_lon"] = (ts_for(1), p.lon0 + dist[i0:i1] * 0.8)

    # single-sample glitches (normal sensor noise, not faults): ~1 per sensor per hour
    for s_name in ("vibration", "current", "pressure", "temperature"):
        ts_, val = out[s_name]
        m = rng.random(len(val)) < (1 / 3600) / SENSOR_RATES[s_name]
        if m.any():
            val = val.copy()
            val[m] = val[m] * rng.choice([0.0, 3.0, 4.0], size=m.sum()) + (s_name == "temperature") * 25.0
            out[s_name] = (ts_, val)
    return out


def mode_at(tl: Timeline, t_end: float) -> int:
    i = int(round(t_end - tl.t0)) - 1
    return int(tl.mode[min(max(i, 0), tl.n - 1)])
