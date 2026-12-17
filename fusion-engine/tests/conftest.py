import pickle
from pathlib import Path

import pytest

from app.core.pipeline import T0, make_fleet, train_bundle

CACHE = Path("/tmp/uc34_test_bundle_v2.pkl")


@pytest.fixture(scope="session")
def small_fleet():
    """4 h train / 8 h hold-out on 6 assets — deterministic."""
    assets = ["PMP-01", "PMP-02", "PMP-03", "MOB-01", "MOB-02", "MOB-03"]
    if CACHE.exists():
        return pickle.loads(CACHE.read_bytes())
    train = make_fleet(4, seed=1, faults=False, t0=T0, assets=assets, workers=2)
    bundle = train_bundle(train, "test")
    test = make_fleet(8, seed=2, faults=True, t0=T0 + 4 * 3600, assets=assets, workers=2)
    data = (bundle, train, test)
    CACHE.write_bytes(pickle.dumps(data))
    return data
