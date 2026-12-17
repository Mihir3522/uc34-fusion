"""FR-002: resampling / alignment without leakage."""
import numpy as np

from app.core.windowing import FIELD_INDEX, AssetStream, bucket_stats, windows_from_buckets


def test_bucket_boundaries_are_right_closed():
    ts = np.array([0.5, 1.0, 1.01, 2.0])
    v = np.array([1.0, 3.0, 10.0, 20.0])
    b = bucket_stats({"temperature": (ts, v)}, t_first_end=1.0, n=2)
    assert b[0, FIELD_INDEX["temp"]] == 2.0      # (0,1] -> 0.5 and 1.0
    assert b[1, FIELD_INDEX["temp"]] == 15.0     # (1,2] -> 1.01 and 2.0


def test_no_future_leakage():
    """Changing data after t must not change the window ending at t."""
    n = 60
    ts = np.arange(1, n + 1, dtype=float)
    v = np.ones(n)
    a = windows_from_buckets(bucket_stats({"temperature": (ts, v)}, 1.0, n))
    v2 = v.copy()
    v2[40:] = 999.0                               # future spike
    b = windows_from_buckets(bucket_stats({"temperature": (ts, v2)}, 1.0, n))
    col = FIELD_INDEX["temp"]
    assert np.allclose(a[:40, col], b[:40, col], equal_nan=True)
    assert b[45, col] == 999.0


def test_multi_rate_alignment_counts():
    t = np.arange(1, 50 * 5 + 1) / 50.0            # 5 s of 50 Hz
    vib = np.sin(t * 100)
    cur_t = np.arange(1, 10 * 5 + 1) / 10.0        # 10 Hz
    b = bucket_stats({"vibration": (t, vib), "current": (cur_t, np.full(len(cur_t), 7.0))}, 1.0, 5)
    assert np.all(b[:, FIELD_INDEX["cur_mean"]] == 7.0)
    assert np.all(b[:, FIELD_INDEX["vib_rms"]] > 0)


def test_late_samples_are_dropped_not_backfilled():
    s = AssetStream("A", allowed_lateness=1.0)
    for k in range(1, 15):
        s.add("temperature", float(k), 20.0)
    out = s.advance()
    assert out and out[-1][0] == 13               # watermark = 14 - 1
    s.add("temperature", 12.5, 500.0)              # bucket 13 already closed
    assert s.late_dropped == 1
    s.add("temperature", 15.0, 20.0)
    out2 = s.advance()
    assert all(w[FIELD_INDEX["temp"]] == 20.0 for _, w, _ in out2)
