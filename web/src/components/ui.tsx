import { useEffect, useRef, useState } from 'react';
import type { AssetView, Sensor } from '../types';

export const SENSORS: Sensor[] = ['vibration', 'temperature', 'current', 'pressure'];
export const SENSOR_LABEL: Record<Sensor, string> = {
  vibration: 'Vibration', temperature: 'Bearing temp.', current: 'Motor current', pressure: 'Pressure',
};
export const SENSOR_UNIT: Record<string, string> = {
  vibration: 'mm/s', temperature: '°C', current: 'A', pressure: 'bar', speed: 'km/h',
};

/** Polls `fn` every `ms` while mounted; keeps the last good value on transient errors. */
export function usePoll<T>(fn: () => Promise<T>, ms: number, deps: unknown[] = []) {
  const [data, setData] = useState<T | null>(null);
  const [error, setError] = useState<string | null>(null);
  const fnRef = useRef(fn);
  fnRef.current = fn;
  useEffect(() => {
    let alive = true;
    const tick = () => fnRef.current().then((d) => { if (alive) { setData(d); setError(null); } })
      .catch((e: Error) => alive && setError(e.message));
    tick();
    const h = setInterval(tick, ms);
    return () => { alive = false; clearInterval(h); };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, deps);
  return { data, error, reload: () => fnRef.current().then(setData) };
}

const STATUS: Record<AssetView['status'], { color: string; icon: string; label: string }> = {
  GOOD: { color: 'var(--good)', icon: '●', label: 'Good' },
  WATCH: { color: 'var(--warning)', icon: '▲', label: 'Watch' },
  CRITICAL: { color: 'var(--critical)', icon: '◆', label: 'Critical' },
  STALE: { color: 'var(--text-muted)', icon: '○', label: 'Stale' },
  NO_DATA: { color: 'var(--text-muted)', icon: '○', label: 'No data' },
};

export function StatusPill({ status }: { status: AssetView['status'] }) {
  const s = STATUS[status];
  return <span className="status" style={{ color: s.color }}><span aria-hidden>{s.icon}</span>{s.label}</span>;
}

export function hiColor(h: number | null | undefined) {
  if (h == null) return 'var(--text-muted)';
  return h >= 80 ? 'var(--good)' : h >= 50 ? 'var(--warning)' : 'var(--critical)';
}

export function SeverityPill({ severity }: { severity: string }) {
  const m: Record<string, [string, string]> = { CRITICAL: ['var(--critical)', '◆'], MAJOR: ['var(--serious)', '▲'], MINOR: ['var(--warning)', '●'] };
  const [c, i] = m[severity] ?? ['var(--text-muted)', '○'];
  return <span className="status" style={{ color: c }}><span aria-hidden>{i}</span>{severity}</span>;
}

/** Stacked share bar of sensor contributions (FR-005), with a legend so colour is never the only cue. */
export function DriverBar({ drivers, legend = true }: { drivers: Partial<Record<Sensor, number>>; legend?: boolean }) {
  const items = SENSORS.map((s) => [s, drivers[s] ?? 0] as const).filter(([, v]) => v > 0.005).sort((a, b) => b[1] - a[1]);
  return (
    <div>
      <div className="drivers" role="img" aria-label={items.map(([s, v]) => `${SENSOR_LABEL[s]} ${Math.round(v * 100)}%`).join(', ')}>
        {items.map(([s, v]) => <div key={s} title={`${SENSOR_LABEL[s]}: ${Math.round(v * 100)}%`} style={{ width: `${v * 100}%`, background: `var(--sensor-${s})` }} />)}
      </div>
      {legend && (
        <div className="legend">
          {items.map(([s, v]) => <span key={s}><i style={{ background: `var(--sensor-${s})` }} />{SENSOR_LABEL[s]} {Math.round(v * 100)}%</span>)}
        </div>
      )}
    </div>
  );
}

export function ago(iso: string | null | undefined): string {
  if (!iso) return '—';
  const s = Math.max(0, Math.round((Date.now() - new Date(iso).getTime()) / 1000));
  if (s < 60) return `${s}s ago`;
  if (s < 3600) return `${Math.round(s / 60)} min ago`;
  return `${Math.round(s / 3600)} h ago`;
}

export const fmt = (v: number | null | undefined, d = 1) => (v == null || Number.isNaN(v) ? '—' : v.toFixed(d));
export const pct = (v: number | null | undefined, d = 0) => (v == null ? '—' : `${(v * 100).toFixed(d)}%`);
