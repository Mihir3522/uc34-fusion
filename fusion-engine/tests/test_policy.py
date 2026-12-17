"""FR-007: grouping / dedup / suppression reference policy and the baseline."""
import numpy as np

from app.core.policy import AssetPolicy, StreamingBaseline, baseline_alarms, transition_guard
from app.core.windowing import FIELD_INDEX


def run(flags, start=0):
    p = AssetPolicy()
    return [e for i, f in enumerate(flags) if (e := p.step(start + i, f))]


def test_k_of_n_opens_once_and_groups():
    ev = run([True, False, True, True] + [True] * 50)
    kinds = [e.kind for e in ev]
    assert kinds.count("created") == 1
    assert kinds.count("updated") >= 50


def test_isolated_spike_does_not_alert():
    assert run([False] * 10 + [True] + [False] * 10 + [True, True] + [False] * 10) == []


def test_clear_then_reopen_within_cooldown_is_not_new_alert():
    flags = [True] * 5 + [False] * 130 + [True] * 5
    kinds = [e.kind for e in run(flags)]
    assert kinds.count("created") == 1 and "cleared" in kinds and kinds.count("reopened") == 1


def test_new_alert_after_cooldown():
    flags = [True] * 5 + [False] * 800 + [True] * 5
    assert [e.kind for e in run(flags)].count("created") == 2


def test_transition_guard():
    m = np.array([0] * 15 + [1] * 15)
    g = transition_guard(m)
    assert not g[:10].any() and g[10:15].all() and not g[15:25].any() and g[25:].all()


def test_baseline_rising_edges_and_tuned():
    v = np.zeros((20, len(FIELD_INDEX)))
    v[:, FIELD_INDEX["temp"]] = [0, 9, 9, 0, 9, 0, 9, 9, 9, 9, 9, 9, 0, 0, 0, 0, 0, 0, 0, 0]
    times = np.arange(20.0)
    lim = {"temperature": ("HIGH", 5.0)}
    assert len(baseline_alarms(times, v, lim, FIELD_INDEX)) == 3
    assert len(baseline_alarms(times, v, lim, FIELD_INDEX, debounce_s=5, rearm_s=60)) == 1
    sb = StreamingBaseline(lim, FIELD_INDEX)
    assert sum(len(sb.step(t, v[i])) for i, t in enumerate(times)) == 3
