"""FR-003 / FR-004 / FR-005 acceptance on a hold-out set."""
import numpy as np

from app.core.models import SENSORS, anomaly_matrix, health_from_ratio, sensor_shares
from app.core.pipeline import evaluate, score_asset


def test_mode_accuracy(small_fleet):
    bundle, _, test = small_fleet
    correct = total = 0
    for d in test:
        pm, _ = bundle.mode.predict(d.windows)
        correct += (pm == d.true_mode).sum()
        total += len(pm)
    assert correct / total >= 0.90


def test_f1_target(small_fleet):
    bundle, _, test = small_fleet
    r = evaluate(bundle, test)
    assert r["methods"]["fusion"]["f1"] >= 0.7
    assert r["methods"]["fusion"]["falseAlarmsPerAssetPerDay"] <= 0.5 * r["methods"]["threshold"]["falseAlarmsPerAssetPerDay"]


def test_contributions_sum_to_one(small_fleet):
    bundle, _, test = small_fleet
    s = score_asset(bundle, test[0])
    nz = s.shares.sum(1) > 0
    assert np.allclose(s.shares[nz].sum(1), 1.0)


def test_contributions_decompose_score(small_fleet):
    bundle, _, test = small_fleet
    d = test[0]
    pm, _ = bundle.mode.predict(d.windows)
    X = anomaly_matrix(d.windows)
    mdl = bundle.anomaly.model_for(d.asset_id, int(pm[100]), True)
    d2, c = mdl.score(X[100:101])
    assert np.isclose(c.sum(), d2[0])


def test_every_alert_has_explanation(small_fleet):
    bundle, _, test = small_fleet
    for d in test:
        s = score_asset(bundle, d)
        for ev in s.alerts:
            i = int(np.searchsorted(s.times, ev.t))
            assert s.shares[i].sum() > 0.99
            assert SENSORS[int(s.shares[i].argmax())] in SENSORS


def test_bearing_fault_names_vibration_and_temperature(small_fleet):
    """Demo scenario: injected bearing wear -> explained alert driven by vibration + temperature."""
    from uc34sim.fleet import build_timeline, inject_fault, render

    from app.core.pipeline import T0, AssetData
    from app.core.windowing import WINDOW_S, bucket_stats, windows_from_buckets

    bundle = small_fleet[0]
    n, t0 = 1800, T0 + 20 * 3600
    tl = build_timeline("PMP-01", t0, n, seed=11, faults=False)
    inject_fault(tl, "bearing_wear", 600, 900, severity=0.9)
    sig = render(tl, 0, n, 11)
    b = bucket_stats(sig, t0 + 1, n)
    w = windows_from_buckets(b)
    v = np.arange(n) >= WINDOW_S - 1
    d = AssetData("PMP-01", (t0 + np.arange(1, n + 1))[v], b[v], w[v], tl.mode[v].astype(int),
                  [f.to_dict() for f in tl.faults])
    s = score_asset(bundle, d)
    f = d.faults[0]
    assert [e.kind for e in s.alerts].count("created") == 1
    sel = (s.times > f["start"] + 450) & (s.times <= f["end"]) & s.anomalous
    top2 = set(np.array(SENSORS)[np.argsort(-s.shares[sel].mean(0))[:2]])
    assert top2 == {"vibration", "temperature"}
    assert s.health[sel].min() < 30


def test_health_index_shape():
    assert health_from_ratio(0.0) == 100.0
    assert 49 < health_from_ratio(1.5) < 51
    assert health_from_ratio(5.0) < 5
    assert np.all(np.diff(health_from_ratio(np.linspace(0, 5, 50))) <= 0)


def test_sensor_shares_ignore_negative_terms():
    c = np.array([[2.0, -1.0, 0, 0, 0, 0, 2.0]])
    s = sensor_shares(c)
    assert np.isclose(s[0, SENSORS.index("vibration")], 0.5)
    assert np.isclose(s[0, SENSORS.index("temperature")], 0.5)
