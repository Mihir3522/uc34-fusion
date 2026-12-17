"""Training and offline evaluation pipeline (AI Evaluation & Benchmarking).

Data split (leakage-free, time-based):
    train : hours [0, TRAIN_H)            faults disabled  -> fit mode detector + per-asset/mode models
    test  : hours [TRAIN_H, TRAIN_H+EVAL_H) faults injected -> all reported KPIs
The test period starts after the train period and uses a different random seed.
"""
from __future__ import annotations

import time
from concurrent.futures import ProcessPoolExecutor
from dataclasses import dataclass

import numpy as np

from uc34sim.fleet import AssetProfile, asset_ids, build_timeline, render

from .models import SETTLE_WINDOWS, AnomalyEngine, ModeDetector, ModelBundle, anomaly_matrix, run_length, smooth_health
from .policy import AssetPolicy, baseline_alarms, transition_guard
from .windowing import FIELD_INDEX, WINDOW_S, bucket_stats, windows_from_buckets

T0 = 1_766_000_000.0  # fixed epoch origin for reproducible datasets
CHUNK_S = 3600


@dataclass
class AssetData:
    asset_id: str
    times: np.ndarray       # window end times
    buckets: np.ndarray
    windows: np.ndarray
    true_mode: np.ndarray
    faults: list


def make_asset_data(asset_id: str, t0: float, hours: float, seed: int, faults: bool) -> AssetData:
    n = int(hours * 3600)
    tl = build_timeline(asset_id, t0, n, seed=seed, faults=faults)
    parts = []
    for i0 in range(0, n, CHUNK_S):
        i1 = min(n, i0 + CHUNK_S)
        sig = render(tl, i0, i1, seed)
        parts.append(bucket_stats(sig, t0 + i0 + 1, i1 - i0))
    buckets = np.vstack(parts)
    win = windows_from_buckets(buckets, WINDOW_S)
    times = t0 + np.arange(1, n + 1)
    valid = np.arange(n) >= WINDOW_S - 1
    return AssetData(asset_id, times[valid], buckets[valid], win[valid], tl.mode[valid].astype(int),
                     [f.to_dict() for f in tl.faults])


def _make(args):
    return make_asset_data(*args)


def make_fleet(hours: float, seed: int, faults: bool, t0: float, assets: list[str] | None = None,
               workers: int = 2) -> list[AssetData]:
    assets = assets or asset_ids()
    jobs = [(a, t0, hours, seed, faults) for a in assets]
    if workers > 1:
        with ProcessPoolExecutor(workers) as ex:
            return list(ex.map(_make, jobs))
    return [_make(j) for j in jobs]


def train_bundle(train: list[AssetData], version: str, quantile: float = 0.999, margin: float = 3.0) -> ModelBundle:
    W = np.vstack([d.windows for d in train])
    M = np.concatenate([d.true_mode for d in train])
    mode = ModeDetector().fit(W, M)
    ids, modes, Xs, st = [], [], [], []
    for d in train:
        pm, _ = mode.predict(d.windows)
        guard = transition_guard(pm)
        ids.append(np.full(guard.sum(), d.asset_id))
        modes.append(pm[guard])
        Xs.append(anomaly_matrix(d.windows)[guard])
        st.append((run_length(pm) >= SETTLE_WINDOWS)[guard])
    eng = AnomalyEngine(quantile=quantile, margin=margin).fit(np.concatenate(ids), np.concatenate(modes), np.vstack(Xs),
                                                              np.concatenate(st))
    return ModelBundle(version=version, mode=mode, anomaly=eng)


@dataclass
class ScoredAsset:
    asset_id: str
    times: np.ndarray
    mode_pred: np.ndarray
    ratio: np.ndarray
    shares: np.ndarray
    anomalous: np.ndarray
    health: np.ndarray
    alerts: list            # policy events
    baseline: list
    baseline_tuned: list


def score_asset(bundle: ModelBundle, d: AssetData) -> ScoredAsset:
    pm, _ = bundle.mode.predict(d.windows)
    X = anomaly_matrix(d.windows)
    ratio, shares = bundle.anomaly.score(d.asset_id, pm, X, run_length(pm) >= SETTLE_WINDOWS)
    guard = transition_guard(pm)
    anomalous = (ratio > 1.0) & guard
    health = smooth_health(np.where(guard, ratio, 0.0))
    pol = AssetPolicy()
    events = []
    for t, a in zip(d.times, anomalous):
        ev = pol.step(float(t), bool(a))
        if ev and ev.kind in ("created", "reopened"):
            events.append(ev)
    limits = AssetProfile.for_asset(d.asset_id).threshold_limits()
    base = baseline_alarms(d.times, d.buckets, limits, FIELD_INDEX)
    tuned = baseline_alarms(d.times, d.buckets, limits, FIELD_INDEX, debounce_s=5, rearm_s=60)
    return ScoredAsset(d.asset_id, d.times, pm, ratio, shares, anomalous, health, events, base, tuned)


# ----------------------------------------------------------------------------- metrics
def _prf(tp_alerts: int, n_alerts: int, detected: int, n_events: int) -> dict:
    p = tp_alerts / n_alerts if n_alerts else 0.0
    r = detected / n_events if n_events else 0.0
    f1 = 2 * p * r / (p + r) if p + r else 0.0
    return {"precision": round(p, 4), "recall": round(r, 4), "f1": round(f1, 4)}


def evaluate(bundle: ModelBundle, test: list[AssetData], grace_s: float = 120.0) -> dict:
    t_start = time.time()
    hours = (test[0].times[-1] - test[0].times[0] + 1) / 3600
    days = hours / 24
    n_assets = len(test)
    agg = {m: {"alerts": 0, "tp_alerts": 0, "events": 0, "detected": 0, "lead": []} for m in ("fusion", "threshold", "threshold_tuned")}
    by_type: dict = {}
    mode_correct = mode_total = 0
    win_tp = win_fp = win_fn = 0
    per_asset = []
    hi_drop = []
    for d in test:
        s = score_asset(bundle, d)
        mode_correct += int((s.mode_pred == d.true_mode).sum())
        mode_total += len(d.true_mode)
        in_event = np.zeros(len(d.times), bool)
        for f in d.faults:
            in_event |= (d.times > f["start"]) & (d.times <= f["end"])
        win_tp += int((s.anomalous & in_event).sum())
        win_fp += int((s.anomalous & ~in_event).sum())
        win_fn += int((~s.anomalous & in_event).sum())

        triggers = {
            "fusion_all": [e.t for e in s.alerts],
            "fusion_new": [e.t for e in s.alerts if e.kind == "created"],
            "threshold": [a["t"] for a in s.baseline],
            "threshold_tuned": [a["t"] for a in s.baseline_tuned],
        }
        row = {"assetId": d.asset_id, "events": len(d.faults)}
        for method, trig_all, trig_count in (("fusion", triggers["fusion_all"], triggers["fusion_new"]),
                                             ("threshold", triggers["threshold"], triggers["threshold"]),
                                             ("threshold_tuned", triggers["threshold_tuned"], triggers["threshold_tuned"])):
            faults = d.faults
            tp = sum(1 for t in trig_count if any(f["start"] <= t <= f["end"] + grace_s for f in faults))
            fp = len(trig_count) - tp
            agg[method]["alerts"] += len(trig_count)
            agg[method]["tp_alerts"] += tp
            agg[method]["events"] += len(d.faults)
            for f in d.faults:
                hits = [t for t in trig_all if f["start"] <= t <= f["end"] + grace_s]
                bt = by_type.setdefault(f["faultType"], {}).setdefault(method, [0, 0])
                bt[1] += 1
                if hits:
                    bt[0] += 1
                    agg[method]["detected"] += 1
                    agg[method]["lead"].append(min(hits) - f["start"])
            row[f"{method}FalseAlarms"] = fp
            row[f"{method}Alarms"] = len(trig_count)
        for f in d.faults:
            sel = (d.times > f["start"]) & (d.times <= f["end"])
            if sel.any():
                hi_drop.append(float(s.health[sel].min()))
        per_asset.append(row)

    res = {"testHours": round(float(hours), 2), "assets": n_assets, "graceSeconds": grace_s, "methods": {}}
    for m, a in agg.items():
        fp = a["alerts"] - a["tp_alerts"]
        res["methods"][m] = {
            **_prf(a["tp_alerts"], a["alerts"], a["detected"], a["events"]),
            "alarms": a["alerts"], "falseAlarms": fp, "events": a["events"], "detectedEvents": a["detected"],
            "falseAlarmsPerAssetPerDay": round(float(fp / (n_assets * days)), 3),
            "meanDetectionDelayS": round(float(np.mean(a["lead"])), 1) if a["lead"] else None,
        }
    fz, th = res["methods"]["fusion"], res["methods"]["threshold"]
    tt = res["methods"]["threshold_tuned"]
    red = lambda a, b: round(100 * (1 - a / b), 1) if b else None  # noqa: E731
    res["falseAlarmReductionPct"] = red(fz["falseAlarmsPerAssetPerDay"], th["falseAlarmsPerAssetPerDay"])
    res["falseAlarmReductionVsTunedPct"] = red(fz["falseAlarmsPerAssetPerDay"], tt["falseAlarmsPerAssetPerDay"])
    res["recallByFaultType"] = {ft: {m: f"{v[0]}/{v[1]}" for m, v in d.items()} for ft, d in by_type.items()}
    res["modeAccuracy"] = round(mode_correct / mode_total, 4)
    wp = win_tp / (win_tp + win_fp) if win_tp + win_fp else 0
    wr = win_tp / (win_tp + win_fn) if win_tp + win_fn else 0
    res["windowLevel"] = {"precision": round(wp, 4), "recall": round(wr, 4),
                          "f1": round(2 * wp * wr / (wp + wr), 4) if wp + wr else 0}
    res["healthIndexMinDuringFaults"] = {"median": round(float(np.median(hi_drop)), 1) if hi_drop else None}
    res["perAsset"] = per_asset
    res["evaluationSeconds"] = round(time.time() - t_start, 1)
    return res


def run_full(train_hours: float = 4, test_hours: float = 24, version: str = "v1", workers: int = 2,
             assets: list[str] | None = None) -> tuple[ModelBundle, dict]:
    train = make_fleet(train_hours, seed=1, faults=False, t0=T0, assets=assets, workers=workers)
    bundle = train_bundle(train, version)
    test = make_fleet(test_hours, seed=2, faults=True, t0=T0 + train_hours * 3600, assets=assets, workers=workers)
    report = evaluate(bundle, test)
    report["trainHours"] = train_hours
    report["modelVersion"] = version
    bundle.metrics = {k: v for k, v in report.items() if k != "perAsset"}
    return bundle, report
