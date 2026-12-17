"""Model Registry: versioned model bundles in MinIO (S3) with a local cache.

Layout (bucket ``models``):
    fusion/<version>/bundle.joblib
    fusion/<version>/metadata.json     # metrics, created_at, trained_by
    fusion/<version>/evaluation.json   # full evaluation report
    fusion/ACTIVE                      # text: active version
"""
from __future__ import annotations

import io
import json
import logging
import os
import time
from pathlib import Path

from .config import settings
from .core.models import ModelBundle

log = logging.getLogger("registry")


class ModelRegistry:
    def __init__(self):
        self.local = Path(settings.model_dir)
        self.local.mkdir(parents=True, exist_ok=True)
        self.client = None
        if settings.minio_access_key and settings.minio_secret_key:
            try:
                from minio import Minio
                self.client = Minio(settings.minio_endpoint, settings.minio_access_key, settings.minio_secret_key,
                                    secure=settings.minio_secure)
                if not self.client.bucket_exists(settings.minio_bucket):
                    self.client.make_bucket(settings.minio_bucket)
            except Exception as e:  # registry degrades to local storage
                log.warning("MinIO unavailable, using local model store only: %s", e)
                self.client = None

    # -- low level
    def _put(self, key: str, data: bytes) -> None:
        p = self.local / key
        p.parent.mkdir(parents=True, exist_ok=True)
        p.write_bytes(data)
        if self.client:
            self.client.put_object(settings.minio_bucket, key, io.BytesIO(data), len(data))

    def _get(self, key: str) -> bytes | None:
        if self.client:
            try:
                r = self.client.get_object(settings.minio_bucket, key)
                try:
                    return r.read()
                finally:
                    r.close()
                    r.release_conn()
            except Exception as e:
                log.debug("MinIO get %s failed, falling back to local: %s", key, e)
        p = self.local / key
        return p.read_bytes() if p.exists() else None

    def _list_versions(self) -> list[str]:
        names = set()
        if self.client:
            try:
                for o in self.client.list_objects(settings.minio_bucket, prefix="fusion/", recursive=False):
                    n = o.object_name.rstrip("/").split("/")[-1]
                    if n != "ACTIVE":
                        names.add(n)
            except Exception as e:
                log.debug("MinIO list failed: %s", e)
        d = self.local / "fusion"
        if d.exists():
            names |= {p.name for p in d.iterdir() if p.is_dir()}
        return sorted(names)

    # -- public
    def save(self, bundle: ModelBundle, report: dict | None, trained_by: str) -> dict:
        meta = {"version": bundle.version, "createdAt": bundle.created_at, "trainedBy": trained_by,
                "metrics": bundle.metrics}
        self._put(f"fusion/{bundle.version}/bundle.joblib", bundle.to_bytes())
        self._put(f"fusion/{bundle.version}/metadata.json", json.dumps(meta, default=float).encode())
        if report:
            self._put(f"fusion/{bundle.version}/evaluation.json", json.dumps(report, default=float).encode())
        return meta

    def activate(self, version: str) -> None:
        if self._get(f"fusion/{version}/bundle.joblib") is None:
            raise KeyError(version)
        self._put("fusion/ACTIVE", version.encode())

    def active_version(self) -> str | None:
        b = self._get("fusion/ACTIVE")
        return b.decode().strip() if b else None

    def load(self, version: str) -> ModelBundle | None:
        b = self._get(f"fusion/{version}/bundle.joblib")
        return ModelBundle.from_bytes(b) if b else None

    def metadata(self, version: str) -> dict | None:
        b = self._get(f"fusion/{version}/metadata.json")
        return json.loads(b) if b else None

    def evaluation(self, version: str) -> dict | None:
        b = self._get(f"fusion/{version}/evaluation.json")
        return json.loads(b) if b else None

    def list(self) -> list[dict]:
        active = self.active_version()
        out = []
        for v in self._list_versions():
            m = self.metadata(v) or {"version": v}
            m["active"] = v == active
            out.append(m)
        return out

    @staticmethod
    def new_version() -> str:
        return time.strftime("v%Y%m%d-%H%M%S", time.gmtime()) + f"-{os.getpid() % 1000:03d}"
