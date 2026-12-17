import { accessToken } from './auth';
import { config } from './config';
import * as mock from './mock';
import type { AlertView, AssetView, EvaluationReport, HealthPoint, LiveComparison, Me, ModelInfo } from './types';

export class ApiError extends Error {
  constructor(public status: number, message: string) {
    super(message);
  }
}

async function call<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers);
  const token = accessToken();
  if (token) headers.set('Authorization', `Bearer ${token}`);
  if (init.body) headers.set('Content-Type', 'application/json');
  const res = await fetch(path, { ...init, headers });
  if (!res.ok) throw new ApiError(res.status, `${res.status} ${res.statusText}`);
  return res.status === 204 ? (undefined as T) : ((await res.json()) as T);
}

export const api = {
  me: (): Promise<Me> => (config.mock ? mock.me() : call('/api/v1/me')),
  assets: (): Promise<AssetView[]> => (config.mock ? mock.assets() : call('/api/v1/assets')),
  asset: (id: string): Promise<AssetView> => (config.mock ? mock.asset(id) : call(`/api/v1/assets/${encodeURIComponent(id)}`)),
  health: (id: string, minutes = 30): Promise<HealthPoint[]> =>
    config.mock ? mock.health(id, minutes) : call(`/api/v1/assets/${encodeURIComponent(id)}/health?minutes=${minutes}`),
  alerts: (q: { status?: string; assetId?: string } = {}): Promise<AlertView[]> => {
    if (config.mock) return mock.alerts(q);
    const p = new URLSearchParams();
    if (q.status) p.set('status', q.status);
    if (q.assetId) p.set('assetId', q.assetId);
    return call(`/api/v1/alerts?${p}`);
  },
  acknowledge: (id: number, note?: string): Promise<AlertView> =>
    config.mock ? mock.act(id, 'ACKNOWLEDGED') : call(`/api/v1/alerts/${id}/acknowledge`, { method: 'POST', body: JSON.stringify({ note }) }),
  resolve: (id: number, note?: string): Promise<AlertView> =>
    config.mock ? mock.act(id, 'RESOLVED') : call(`/api/v1/alerts/${id}/resolve`, { method: 'POST', body: JSON.stringify({ note }) }),
  comparison: (hours: number): Promise<LiveComparison> =>
    config.mock ? mock.comparison(hours) : call(`/api/v1/comparison/summary?hours=${hours}`),
  evaluation: (): Promise<EvaluationReport> => (config.mock ? mock.evaluation() : call('/ai/v1/evaluation/latest')),
  models: (): Promise<ModelInfo[]> => (config.mock ? mock.models() : call('/ai/v1/models')),
  train: (): Promise<{ jobId: string; status: string }> =>
    config.mock ? Promise.resolve({ jobId: 'mock', status: 'QUEUED' }) : call('/ai/v1/models/train', { method: 'POST', body: JSON.stringify({}) }),
  activate: (v: string): Promise<unknown> =>
    config.mock ? Promise.resolve({}) : call(`/ai/v1/models/${encodeURIComponent(v)}/activate`, { method: 'POST' }),
};
