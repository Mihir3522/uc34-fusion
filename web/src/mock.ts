/**
 * Offline demo data for UI development and screenshots only (enabled with window.__UC34__.mock).
 * The evaluation report is the real hold-out result produced by fusion-engine; the live fleet is synthetic.
 */
import report from './mockReport.json';
import type { AlertView, AssetView, EvaluationReport, HealthPoint, LiveComparison, Me, ModelInfo, Mode } from './types';

const ids = [...Array.from({ length: 10 }, (_, i) => `PMP-${String(i + 1).padStart(2, '0')}`),
  ...Array.from({ length: 10 }, (_, i) => `MOB-${String(i + 1).padStart(2, '0')}`)];
const modes: Mode[] = ['load', 'idle', 'transit'];
const t0 = Date.now();

function hi(id: string, t: number): number {
  if (id === 'PMP-07') return Math.max(8, 96 - Math.max(0, (t - t0) / 1000 + 120) * 0.35);
  if (id === 'MOB-04') return 71 + 3 * Math.sin(t / 9000);
  return 94 + 4 * Math.sin(t / 7000 + id.charCodeAt(5));
}

const alertList: AlertView[] = [
  {
    id: 41, assetId: 'PMP-07', status: 'OPEN', active: true, severity: 'CRITICAL', mode: 'load', primaryDriver: 'vibration',
    drivers: { vibration: 0.52, temperature: 0.36, current: 0.08, pressure: 0.04 },
    explanation: 'Abnormal combination in LOAD mode (3.4x normal limit), driven by vibration (52%) and bearing temperature (36%). Pattern is consistent with bearing wear / lubrication loss.',
    hypothesis: 'bearing wear / lubrication loss', triggerWindowEnd: new Date(t0 - 95_000).toISOString(),
    createdAt: new Date(t0 - 93_400).toISOString(), lastSeenAt: new Date(t0).toISOString(), clearedAt: null,
    occurrences: 96, reopenCount: 0, peakRatio: 3.4, minHealth: 22, latencyMs: 1600, acknowledgedBy: null, resolvedBy: null, note: null,
  },
  {
    id: 38, assetId: 'MOB-04', status: 'ACKNOWLEDGED', active: true, severity: 'MAJOR', mode: 'load', primaryDriver: 'pressure',
    drivers: { pressure: 0.61, vibration: 0.27, current: 0.1, temperature: 0.02 },
    explanation: 'Abnormal combination in LOAD mode (1.8x normal limit), driven by discharge pressure (61%) and vibration (27%). Pattern is consistent with cavitation (check suction side).',
    hypothesis: 'cavitation (check suction side)', triggerWindowEnd: new Date(t0 - 640_000).toISOString(),
    createdAt: new Date(t0 - 638_200).toISOString(), lastSeenAt: new Date(t0 - 4000).toISOString(), clearedAt: null,
    occurrences: 410, reopenCount: 1, peakRatio: 1.8, minHealth: 48, latencyMs: 1800, acknowledgedBy: 'operator', resolvedBy: null, note: 'Crew checking suction strainer',
  },
];

const delay = <T,>(v: T) => new Promise<T>((r) => setTimeout(() => r(structuredClone(v)), 120));

function view(id: string): AssetView {
  const t = Date.now();
  const h = hi(id, t);
  const m: Mode = id === 'PMP-07' || id === 'MOB-04' ? 'load' : modes[(id.charCodeAt(5) + Math.floor(t / 60000)) % (id.startsWith('PMP') ? 2 : 3)];
  const status = h >= 80 ? 'GOOD' : h >= 50 ? 'WATCH' : 'CRITICAL';
  const contributions = id === 'PMP-07' ? { vibration: 0.52, temperature: 0.36, current: 0.08, pressure: 0.04 }
    : { vibration: 0.3, temperature: 0.2, current: 0.25, pressure: 0.25 };
  return {
    assetId: id, name: id.startsWith('PMP') ? `Pump skid ${id.slice(4)}` : `Mobile pump unit ${id.slice(4)}`,
    assetType: id.startsWith('PMP') ? 'PUMP_SKID' : 'MOBILE_PUMP', site: id.startsWith('PMP') ? 'Plant A' : 'Fleet North',
    mode: m, modeConfidence: 0.97, healthIndex: h, scoreRatio: h > 90 ? 0.2 : 1.5 * Math.cbrt(100 / h - 1), anomalous: h < 50,
    contributions,
    sensors: { vibration: m === 'idle' ? 0.6 : id === 'PMP-07' ? 4.1 : 2.4, current: m === 'load' ? 48 : 3, pressure: m === 'load' ? 6.1 : 0.2,
      temperature: id === 'PMP-07' ? 61.8 : m === 'load' ? 54 : 37, speed: m === 'transit' ? 52 : 0 },
    modelVersion: 'v20261217-1800', windowEnd: new Date(t - 1500).toISOString(),
    activeAlerts: alertList.filter((a) => a.assetId === id && a.status !== 'RESOLVED').length, status,
  };
}

export const me = (): Promise<Me> => delay({ username: 'demo.engineer', roles: ['RELIABILITY_ENGINEER', 'OPERATOR'] });
export const assets = () => delay(ids.map(view));
export const asset = (id: string) => delay(view(id));
export function health(id: string, minutes: number): Promise<HealthPoint[]> {
  const now = Date.now();
  const pts: HealthPoint[] = [];
  for (let t = now - minutes * 60000; t <= now; t += 5000) {
    const h = id === 'PMP-07' ? Math.min(98, Math.max(8, 97 - Math.max(0, (t - (now - 240_000)) / 1000) * 0.35)) : hi(id, t);
    pts.push({ ts: new Date(t).toISOString(), healthIndex: h, scoreRatio: 0.3, mode: 'load', anomalous: h < 50 });
  }
  return delay(pts);
}
export const alerts = (q: { status?: string; assetId?: string }) =>
  delay(alertList.filter((a) => (!q.status || a.status === q.status) && (!q.assetId || a.assetId === q.assetId)));
export function act(id: number, status: AlertView['status']) {
  const a = alertList.find((x) => x.id === id)!;
  a.status = status;
  if (status === 'ACKNOWLEDGED') a.acknowledgedBy = 'demo.engineer';
  if (status === 'RESOLVED') a.resolvedBy = 'demo.engineer';
  return delay(a);
}
export function comparison(hours: number): Promise<LiveComparison> {
  const th = Math.round(424.6 * 20 * hours / 24);
  return delay({
    from: new Date(Date.now() - hours * 3600e3).toISOString(), to: new Date().toISOString(),
    result: {
      threshold: { alarms: th + 3, falseAlarms: th, precision: 0.24, recall: 0.63, f1: 0.35, falseAlarmsPerAssetPerDay: 424.6, meanDetectionDelayS: 171.8 },
      fusion: { alarms: 4, falseAlarms: 1, precision: 0.75, recall: 1, f1: 0.86, falseAlarmsPerAssetPerDay: 1.2, meanDetectionDelayS: 104.5 },
      falseAlarmReductionPct: 99.7, assets: 20, days: hours / 24,
    },
    perAsset: ids.map((a) => ({ assetId: a, thresholdAlarms: a.startsWith('MOB') ? 30 : 6, fusionAlerts: a === 'PMP-07' || a === 'MOB-04' ? 1 : 0, faults: a === 'PMP-07' || a === 'MOB-04' ? 1 : 0 })),
    thresholdBySensor: { vibration: Math.round(th * 0.62), current: Math.round(th * 0.18), pressure: Math.round(th * 0.13), temperature: Math.round(th * 0.07) },
    meanAlertLatencyMs: 1700, maxAlertLatencyMs: 2300,
  });
}
export const evaluation = () => delay(report as unknown as EvaluationReport);
export const models = (): Promise<ModelInfo[]> =>
  delay([{ version: 'v20261217-1800', createdAt: t0 / 1000, trainedBy: 'bootstrap', active: true, metrics: report as never }]);
