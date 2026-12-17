"""Benchmark: this project's per-asset, per-mode Gaussian model against PyOD detectors (Isolation Forest, ECOD).

    python scripts/benchmark_pyod.py            # writes docs/evidence/pyod_benchmark.json

Same data, split, features, mode detector, transition guard and alert policy for every detector:
train = hours 0-4 without faults (seed 1); test = the next 24 h with injected faults (seed 2).
PyOD detectors are fitted per asset and per mode on all 7 features; their alert threshold is the 99.9th
percentile of their own training scores (the Gaussian model uses the same percentile times its margin).
ROC-AUC and average precision are threshold-free, on mode-stable windows.
"""
from __future__ import annotations

import json
import sys
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "fusion-engine"))

from pyod.models.ecod import ECOD  # noqa: E402
from pyod.models.iforest import IForest  # noqa: E402
from sklearn.metrics import average_precision_score, roc_auc_score  # noqa: E402

from app.core.models import SETTLE_WINDOWS, anomaly_matrix, run_length  # noqa: E402
from app.core.pipeline import T0, make_fleet, train_bundle  # noqa: E402
from app.core.policy import AssetPolicy, transition_guard  # noqa: E402

GRACE = 120.0


def event_metrics(test, flags_by_asset):
    alerts = tp = events = detected = 0
    delays = []
    for d in test:
        pol = AssetPolicy()
        trig_new, trig_all = [], []
        for t, a in zip(d.times, flags_by_asset[d.asset_id]):
            ev = pol.step(float(t), bool(a))
            if ev and ev.kind in ("created", "reopened"):
                trig_all.append(ev.t)
                if ev.kind == "created":
                    trig_new.append(ev.t)
        alerts += len(trig_new)
        tp += sum(1 for t in trig_new if any(f["start"] <= t <= f["end"] + GRACE for f in d.faults))
        events += len(d.faults)
        for f in d.faults:
            hits = [t for t in trig_all if f["start"] <= t <= f["end"] + GRACE]
            if hits:
                detected += 1
                delays.append(min(hits) - f["start"])
    p = tp / alerts if alerts else 0.0
    r = detected / events if events else 0.0
    hours = (test[0].times[-1] - test[0].times[0] + 1) / 3600
    return {"alerts": alerts, "falseAlarms": alerts - tp, "precision": round(p, 4), "recall": round(r, 4),
            "f1": round(2 * p * r / (p + r), 4) if p + r else 0.0,
            "falseAlarmsPerAssetPerDay": round((alerts - tp) / (len(test) * hours / 24), 3),
            "meanDetectionDelayS": round(float(np.mean(delays)), 1) if delays else None}


def main() -> None:
    train = make_fleet(4, seed=1, faults=False, t0=T0)
    test = make_fleet(24, seed=2, faults=True, t0=T0 + 4 * 3600)
    bundle = train_bundle(train, "bench")
    tr = {d.asset_id: d for d in train}

    scores = {"gaussian_per_asset_mode": {}, "pyod_iforest": {}, "pyod_ecod": {}}
    flags = {k: {} for k in scores}
    labels, stable = {}, {}
    for d in test:
        pm, _ = bundle.mode.predict(d.windows)
        guard = transition_guard(pm)
        X = anomaly_matrix(d.windows)
        ratio, _ = bundle.anomaly.score(d.asset_id, pm, X, run_length(pm) >= SETTLE_WINDOWS)
        scores["gaussian_per_asset_mode"][d.asset_id] = ratio
        flags["gaussian_per_asset_mode"][d.asset_id] = (ratio > 1.0) & guard

        t = tr[d.asset_id]
        tpm, _ = bundle.mode.predict(t.windows)
        tg = transition_guard(tpm)
        Xt = anomaly_matrix(t.windows)
        for name, make in (("pyod_iforest", lambda: IForest(n_estimators=100, random_state=34)), ("pyod_ecod", ECOD)):
            s = np.zeros(len(X))
            f = np.zeros(len(X), bool)
            for m in np.unique(pm):
                sel_tr = (tpm == m) & tg & ~np.isnan(Xt).any(1)
                if sel_tr.sum() < 120:
                    continue
                mu = Xt[sel_tr].mean(0)
                det = make().fit(Xt[sel_tr])
                thr = float(np.quantile(det.decision_scores_, 0.999))
                sel = pm == m
                Xs = np.where(np.isnan(X[sel]), mu, X[sel])
                sc = det.decision_function(Xs)
                span = max(thr - float(np.median(det.decision_scores_)), 1e-9)
                s[sel] = (sc - float(np.median(det.decision_scores_))) / span   # 1.0 = that model's threshold
                f[sel] = sc > thr
            scores[name][d.asset_id] = s
            flags[name][d.asset_id] = f & guard

        y = np.zeros(len(d.times), bool)
        for fl in d.faults:
            y |= (d.times > fl["start"]) & (d.times <= fl["end"])
        labels[d.asset_id] = y
        stable[d.asset_id] = guard

    out = {"assets": len(test), "testHours": 24, "faults": sum(len(d.faults) for d in test), "detectors": {}}
    y_all = np.concatenate([labels[d.asset_id][stable[d.asset_id]] for d in test])
    for name in scores:
        s_all = np.concatenate([scores[name][d.asset_id][stable[d.asset_id]] for d in test])
        res = event_metrics(test, flags[name])
        res["windowRocAuc"] = round(float(roc_auc_score(y_all, s_all)), 4)
        res["windowAveragePrecision"] = round(float(average_precision_score(y_all, s_all)), 4)
        out["detectors"][name] = res
    dest = ROOT / "docs" / "evidence" / "pyod_benchmark.json"
    dest.write_text(json.dumps(out, indent=1))
    print(json.dumps(out, indent=1))


if __name__ == "__main__":
    main()
