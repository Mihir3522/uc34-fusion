"""DOM-03 Operating-mode detector and DOM-04 anomaly engine, plus the health index (DOM-05 input).

Anomaly model (per asset x per mode)
------------------------------------
Features are transformed to be roughly Gaussian, then a shrinkage (Ledoit-Wolf)
covariance is fitted on normal training windows of that asset in that mode.

    score  d^2 = (x - mu)^T P (x - mu),   P = Sigma^-1
    contribution_i = (x - mu)_i * (P (x - mu))_i        (sum_i contribution_i = d^2)

Contributions come from the same quantity that is thresholded, so every alert's
explanation is exact (FR-005). They are clipped at 0, grouped by sensor and
normalised to 100 %.

Threshold = quantile q of the training scores x margin (calibrated per asset x mode).
"""
from __future__ import annotations

import io
import json
import time
from dataclasses import dataclass, field

import numpy as np
from sklearn.covariance import LedoitWolf
from sklearn.ensemble import RandomForestClassifier

from .windowing import FIELD_INDEX

MODES = ("idle", "load", "transit")

ANOM_FEATURES = ["vib_rms", "vib_kurt", "cur_mean", "cur_std", "pres_mean", "pres_std", "temp"]
FEATURE_SENSOR = {
    "vib_rms": "vibration", "vib_kurt": "vibration",
    "cur_mean": "current", "cur_std": "current",
    "pres_mean": "pressure", "pres_std": "pressure",
    "temp": "temperature",
}
SENSORS = ["vibration", "current", "pressure", "temperature"]
_LOG = {"vib_rms", "vib_kurt", "cur_std", "pres_std"}
# Noise floor per feature (sensor resolution / repeatability), added to the covariance diagonal so that a
# near-constant signal (e.g. pressure with the pump off) cannot produce huge scores from tiny offsets.
NOISE_FLOOR = np.array([0.03, 0.05, 0.3, 0.1, 0.05, 0.1, 0.5])  # same order as ANOM_FEATURES

MODE_FEATURES = ["speed", "cur_mean", "pres_mean", "vib_rms", "cur_std"]
TEMP_COL = ANOM_FEATURES.index("temp")
SETTLE_WINDOWS = 600  # temperature is only scored after 10 min in the same mode (~3 thermal time constants)


def run_length(modes: np.ndarray) -> np.ndarray:
    """Windows since the predicted mode last changed (0 on the change itself)."""
    n = len(modes)
    if n == 0:
        return np.zeros(0, int)
    change = np.r_[True, modes[1:] != modes[:-1]]
    last = np.maximum.accumulate(np.where(change, np.arange(n), 0))
    return np.arange(n) - last


def anomaly_matrix(win: np.ndarray) -> np.ndarray:
    cols = []
    for f in ANOM_FEATURES:
        c = win[:, FIELD_INDEX[f]]
        cols.append(np.log(np.maximum(c, 1e-3)) if f in _LOG else c)
    return np.column_stack(cols)


def mode_matrix(win: np.ndarray) -> np.ndarray:
    m = np.column_stack([win[:, FIELD_INDEX[f]] for f in MODE_FEATURES])
    m[:, 1] = np.log1p(np.maximum(m[:, 1], 0))
    m[:, 3] = np.log(np.maximum(m[:, 3], 1e-3))
    m[:, 4] = np.log(np.maximum(m[:, 4], 1e-3))
    return np.nan_to_num(m, nan=0.0)


# ----------------------------------------------------------------------------- mode
class ModeDetector:
    def __init__(self, n_estimators: int = 60, seed: int = 34):
        self.clf = RandomForestClassifier(n_estimators=n_estimators, max_depth=10, min_samples_leaf=5,
                                          random_state=seed, n_jobs=1)

    def fit(self, win: np.ndarray, modes: np.ndarray) -> "ModeDetector":
        self.clf.fit(mode_matrix(win), modes)
        return self

    def predict(self, win: np.ndarray) -> tuple[np.ndarray, np.ndarray]:
        proba = self.clf.predict_proba(mode_matrix(win))
        idx = proba.argmax(1)
        return self.clf.classes_[idx].astype(int), proba[np.arange(len(idx)), idx]


# ----------------------------------------------------------------------------- anomaly
@dataclass
class GaussianModel:
    mu: np.ndarray
    precision: np.ndarray
    threshold: float
    n_train: int
    fill: np.ndarray  # imputation values (= mu) for missing features
    cols: np.ndarray | None = None  # feature columns used (None = all)

    def score(self, X: np.ndarray) -> tuple[np.ndarray, np.ndarray]:
        cols = self.cols if self.cols is not None else np.arange(X.shape[1])
        Xs = X[:, cols]
        Xf = np.where(np.isnan(Xs), self.fill, Xs)
        D = Xf - self.mu
        PD = D @ self.precision
        c = D * PD
        contrib = np.zeros((len(X), X.shape[1]))
        contrib[:, cols] = c
        return c.sum(1), contrib


@dataclass
class AnomalyEngine:
    quantile: float = 0.999
    margin: float = 3.0
    min_train: int = 120
    models: dict[tuple[str, int], GaussianModel] = field(default_factory=dict)
    fallback: dict[int, GaussianModel] = field(default_factory=dict)

    @staticmethod
    def _fit(X: np.ndarray, quantile: float, margin: float, cols: np.ndarray) -> GaussianModel | None:
        Xs = X[:, cols]
        Xs = Xs[~np.isnan(Xs).any(1)]
        if len(Xs) < 30:
            return None
        lw = LedoitWolf().fit(Xs)
        prec = np.linalg.pinv(lw.covariance_ + np.diag(NOISE_FLOOR[cols] ** 2))
        D = Xs - lw.location_
        s = np.einsum("ij,jk,ik->i", D, prec, D)
        thr = float(np.quantile(s, quantile) * margin)
        return GaussianModel(lw.location_, prec, thr, len(Xs), lw.location_.copy(), cols)

    def fit(self, asset_ids: np.ndarray, modes: np.ndarray, X: np.ndarray, settled: np.ndarray | None = None) -> "AnomalyEngine":
        """Two models per asset x mode: 'settled' (all features, thermally settled windows) and
        'warm-up' (no temperature, all windows)."""
        settled = np.ones(len(X), bool) if settled is None else settled
        all_cols = np.arange(X.shape[1])
        no_temp = np.array([c for c in all_cols if c != TEMP_COL])

        def fit_pair(sel):
            out = {}
            if sel.sum() >= self.min_train:
                out[False] = self._fit(X[sel], self.quantile, self.margin, no_temp)
            if (sel & settled).sum() >= self.min_train:
                out[True] = self._fit(X[sel & settled], self.quantile, self.margin, all_cols)
            return {k: v for k, v in out.items() if v is not None}

        for m in range(len(MODES)):
            for k, v in fit_pair(modes == m).items():
                self.fallback[(m, k)] = v
        for a in np.unique(asset_ids):
            for m in range(len(MODES)):
                for k, v in fit_pair((asset_ids == a) & (modes == m)).items():
                    self.models[(str(a), m, k)] = v
        return self

    def model_for(self, asset_id: str, mode: int, settled: bool = True) -> GaussianModel | None:
        for k in ((True, False) if settled else (False,)):
            mdl = self.models.get((asset_id, mode, k)) or self.fallback.get((mode, k))
            if mdl is not None:
                return mdl
        return None

    def score(self, asset_id: str, modes: np.ndarray, X: np.ndarray, settled: np.ndarray | None = None):
        """Returns ratio (= d^2 / threshold), sensor contribution shares (n, 4)."""
        n = len(X)
        settled = np.ones(n, bool) if settled is None else settled
        ratio = np.zeros(n)
        shares = np.zeros((n, len(SENSORS)))
        for m in np.unique(modes):
            for st in (True, False):
                sel = (modes == m) & (settled == st)
                if not sel.any():
                    continue
                mdl = self.model_for(asset_id, int(m), st)
                if mdl is None:
                    continue
                d2, c = mdl.score(X[sel])
                ratio[sel] = d2 / mdl.threshold
                shares[sel] = sensor_shares(c)
        return ratio, shares


def sensor_shares(contrib: np.ndarray) -> np.ndarray:
    c = np.maximum(contrib, 0)
    out = np.zeros((len(c), len(SENSORS)))
    for j, f in enumerate(ANOM_FEATURES):
        out[:, SENSORS.index(FEATURE_SENSOR[f])] += c[:, j]
    tot = out.sum(1, keepdims=True)
    return np.divide(out, tot, out=np.zeros_like(out), where=tot > 0)


# ----------------------------------------------------------------------------- health
def health_from_ratio(ratio: np.ndarray | float) -> np.ndarray | float:
    """Instantaneous health 0..100: ~100 when ratio << 1, 50 at ratio 1.5, ~10 at ratio 3."""
    r = np.maximum(np.asarray(ratio, dtype=float), 0)
    return 100.0 / (1.0 + (r / 1.5) ** 3)


class HealthSmoother:
    """EWMA over windows (alpha 0.15 ~ 6 s time constant) so the HI is stable but responsive."""

    def __init__(self, alpha: float = 0.15):
        self.alpha = alpha
        self.state: dict[str, float] = {}

    def update(self, asset_id: str, ratio: float) -> float:
        h = float(health_from_ratio(ratio))
        prev = self.state.get(asset_id, h)
        v = prev + self.alpha * (h - prev)
        self.state[asset_id] = v
        return v


def smooth_health(ratio: np.ndarray, alpha: float = 0.15) -> np.ndarray:
    h = health_from_ratio(ratio)
    out = np.empty_like(h)
    v = h[0] if len(h) else 100.0
    for i, x in enumerate(h):
        v = v + alpha * (x - v)
        out[i] = v
    return out


# ----------------------------------------------------------------------------- bundle
@dataclass
class ModelBundle:
    version: str
    mode: ModeDetector
    anomaly: AnomalyEngine
    metrics: dict = field(default_factory=dict)
    created_at: float = field(default_factory=time.time)

    def to_bytes(self) -> bytes:
        import joblib
        buf = io.BytesIO()
        joblib.dump(self, buf, compress=3)
        return buf.getvalue()

    @staticmethod
    def from_bytes(b: bytes) -> "ModelBundle":
        import joblib
        return joblib.load(io.BytesIO(b))

    def export_edge_json(self) -> str:
        """Portable scorer parameters for edge deployment (no Python objects)."""
        return json.dumps({
            "version": self.version,
            "features": ANOM_FEATURES,
            "logFeatures": sorted(_LOG),
            "settleWindows": SETTLE_WINDOWS,
            "models": {f"{a}|{MODES[m]}|{'settled' if st else 'warmup'}": {
                "mu": g.mu.tolist(), "precision": g.precision.tolist(), "threshold": g.threshold,
                "columns": [ANOM_FEATURES[c] for c in g.cols]}
                for (a, m, st), g in self.anomaly.models.items()},
        })
