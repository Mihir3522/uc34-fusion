"""Kafka worker: telemetry.raw -> FusionEngine -> fusion.windows / baseline.alarms."""
from __future__ import annotations

import json
import logging
import threading
import time

from prometheus_client import Counter, Gauge, Histogram

from .config import settings
from .core.engine import FusionEngine

log = logging.getLogger("worker")

READINGS = Counter("fusion_readings_total", "Sensor readings consumed")
WINDOWS = Counter("fusion_windows_total", "Feature windows scored")
ANOMALOUS = Counter("fusion_anomalous_windows_total", "Windows flagged anomalous")
BASELINE = Counter("fusion_baseline_alarms_total", "Threshold-baseline alarms (rising edges)")
LATE = Counter("fusion_late_readings_total", "Readings dropped as later than the watermark")
BAD = Counter("fusion_bad_messages_total", "Malformed Kafka messages")
LAG = Histogram("fusion_window_emit_delay_seconds", "Wall-clock delay from window end to emit",
                buckets=(0.5, 1, 1.5, 2, 3, 5, 10))
HEALTH = Gauge("fusion_health_index", "Latest health index", ["asset"])


class KafkaWorker(threading.Thread):
    def __init__(self, engine: FusionEngine):
        super().__init__(daemon=True, name="kafka-worker")
        self.engine = engine
        self.stop_evt = threading.Event()
        self.connected = False

    def run(self) -> None:  # pragma: no cover - needs a broker
        from confluent_kafka import Consumer, Producer

        consumer = Consumer({
            "bootstrap.servers": settings.kafka_bootstrap,
            "group.id": settings.kafka_group,
            "auto.offset.reset": "latest",
            "enable.auto.commit": True,
            "max.poll.interval.ms": 300000,
        })
        producer = Producer({"bootstrap.servers": settings.kafka_bootstrap, "linger.ms": 20,
                             "compression.type": "lz4"})
        consumer.subscribe([settings.topic_raw])
        self.connected = True
        last_flush = 0.0
        touched: set[str] = set()
        try:
            while not self.stop_evt.is_set():
                msgs = consumer.consume(num_messages=500, timeout=0.2)
                for m in msgs:
                    if m.error():
                        continue
                    try:
                        body = json.loads(m.value())
                        asset = body["assetId"]
                        rd = [(r["sensor"], r["ts"] / 1000.0, float(r["value"])) for r in body["readings"]]
                    except Exception:
                        BAD.inc()
                        continue
                    late_before = self.engine.stats.late_dropped
                    self.engine.ingest(asset, rd)
                    READINGS.inc(len(rd))
                    LATE.inc(self.engine.stats.late_dropped - late_before)
                    touched.add(asset)
                now = time.time()
                if now - last_flush >= 0.25:
                    # Event-time watermark per asset; wall clock is only used to close
                    # windows of assets whose data stopped (bounded by lateness).
                    for asset in list(self.engine.streams):
                        results, alarms = self.engine.flush(asset, now_event_time=None if asset in touched else now - 5)
                        for r in results:
                            producer.produce(settings.topic_windows, key=asset, value=json.dumps(r))
                            WINDOWS.inc()
                            if r["anomalous"]:
                                ANOMALOUS.inc()
                            LAG.observe(max(0.0, now - r["windowEnd"] / 1000))
                            HEALTH.labels(asset).set(r["healthIndex"])
                        for a in alarms:
                            producer.produce(settings.topic_baseline, key=asset, value=json.dumps({
                                "assetId": asset, "sensor": a["sensor"], "ts": int(a["t"] * 1000),
                                "value": round(a["value"], 3), "limit": a["limit"], "direction": a["direction"]}))
                            BASELINE.inc()
                    producer.poll(0)
                    touched.clear()
                    last_flush = now
        finally:
            producer.flush(5)
            consumer.close()
            self.connected = False
