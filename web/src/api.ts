import { accessToken } from './auth';
import { config } from './config';
import * as mock from './mock';
import type {
  AlertView, ApprovalView, AssetView, AuditView, DeviceView, EvaluationReport, HealthPoint, LiveComparison, Me, ModelInfo,
  ConnectorView, CustomRoles, DocumentView, JobsView, NotificationView, ReportInfo, ReportQuery, ReportResult, RoleInfo,
  SettingView, UserView,
} from './types';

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
  if (!res.ok) throw new ApiError(res.status, await reason(res));
  return res.status === 204 ? (undefined as T) : ((await res.json()) as T);
}

/** The server's own short reason when it gives one ("exports are switched off"), else the status. */
async function reason(res: Response): Promise<string> {
  try {
    const body = (await res.clone().json()) as { message?: string; detail?: string };
    const text = body.message || body.detail;
    if (text && text.length < 200 && text !== 'No message available') return text;
  } catch {
    /* not JSON */
  }
  if (res.status === 403) return 'You do not have permission to do this.';
  return `${res.status} ${res.statusText}`.trim();
}

function authHeaders(): Headers {
  const headers = new Headers();
  const token = accessToken();
  if (token) headers.set('Authorization', `Bearer ${token}`);
  return headers;
}

function save(blob: Blob, filename: string): void {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  a.click();
  URL.revokeObjectURL(url);
}

function reportParams(q: ReportQuery): string {
  const p = new URLSearchParams();
  (Object.keys(q) as (keyof ReportQuery)[]).forEach((k) => {
    if (q[k]) p.set(k, q[k] as string);
  });
  return p.toString();
}

export const api = {
  me: (): Promise<Me> => (config.mock ? mock.me() : call('/api/v1/me')),
  roleMatrix: (): Promise<RoleInfo[]> => (config.mock ? mock.roleMatrix() : call('/api/v1/roles')),
  /** Writes a sign-in or sign-out entry to the audit trail. */
  sessionEvent: (event: 'login' | 'logout'): Promise<unknown> =>
    config.mock ? Promise.resolve({}) : call(`/api/v1/me/session/${event}`, { method: 'POST' }),
  users: (): Promise<UserView[]> => (config.mock ? mock.users() : call('/api/v1/admin/users')),
  createUser: (u: { username: string; firstName: string; lastName: string; email: string; roles: string[] }): Promise<{ user: UserView; temporaryPassword: string }> =>
    config.mock ? mock.createUser(u) : call('/api/v1/admin/users', { method: 'POST', body: JSON.stringify(u) }),
  setUserRoles: (id: string, roles: string[]): Promise<UserView> =>
    config.mock ? mock.setUserRoles(id, roles) : call(`/api/v1/admin/users/${encodeURIComponent(id)}/roles`, { method: 'PUT', body: JSON.stringify({ roles }) }),
  setUserEnabled: (id: string, enabled: boolean): Promise<UserView> =>
    config.mock ? mock.setUserEnabled(id, enabled) : call(`/api/v1/admin/users/${encodeURIComponent(id)}/${enabled ? 'enable' : 'disable'}`, { method: 'POST' }),
  resetUserPassword: (id: string): Promise<{ user: UserView; temporaryPassword: string }> =>
    config.mock ? mock.resetUserPassword(id) : call(`/api/v1/admin/users/${encodeURIComponent(id)}/reset-password`, { method: 'POST' }),
  customRoles: (): Promise<CustomRoles> => (config.mock ? mock.customRoles() : call('/api/v1/admin/custom-roles')),
  saveCustomRole: (r: { name: string; title: string; description: string; permissions: string[] }, isNew: boolean): Promise<CustomRoles> =>
    config.mock ? mock.saveCustomRole(r)
      : call(isNew ? '/api/v1/admin/custom-roles' : `/api/v1/admin/custom-roles/${encodeURIComponent(r.name)}`, { method: isNew ? 'POST' : 'PUT', body: JSON.stringify(r) }),
  deleteCustomRole: (name: string): Promise<CustomRoles> =>
    config.mock ? mock.deleteCustomRole(name) : call(`/api/v1/admin/custom-roles/${encodeURIComponent(name)}`, { method: 'DELETE' }),
  assignCustomRoles: (username: string, roles: string[]): Promise<CustomRoles> =>
    config.mock ? mock.assignCustomRoles(username, roles)
      : call(`/api/v1/admin/custom-roles/assignments/${encodeURIComponent(username)}`, { method: 'PUT', body: JSON.stringify({ roles }) }),
  reports: (): Promise<ReportInfo[]> => (config.mock ? mock.reports() : call('/api/v1/reports/catalogue')),
  runReport: (id: string, q: ReportQuery): Promise<ReportResult> =>
    config.mock ? mock.runReport(id, q) : call(`/api/v1/reports/run/${encodeURIComponent(id)}?${reportParams(q)}`),
  /** Downloads the report exactly as filtered on screen. */
  exportReport: async (id: string, q: ReportQuery): Promise<void> => {
    if (config.mock) {
      const r = await mock.runReport(id, q);
      return save(new Blob([[r.columns, ...r.rows].map((row) => row.join(',')).join('\r\n')], { type: 'text/csv' }), `uc34-${id}.csv`);
    }
    const res = await fetch(`/api/v1/reports/run/${encodeURIComponent(id)}/csv?${reportParams(q)}`, { headers: authHeaders() });
    if (!res.ok) throw new ApiError(res.status, await reason(res));
    return save(await res.blob(), `uc34-${id}.csv`);
  },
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
  notifications: (): Promise<NotificationView[]> => (config.mock ? mock.notifications() : call('/api/v1/notifications')),
  approvals: (): Promise<ApprovalView[]> => (config.mock ? mock.approvals() : call('/api/v1/approvals')),
  requestActivation: (version: string, note?: string): Promise<ApprovalView> =>
    config.mock ? mock.requestActivation(version) : call('/api/v1/approvals', { method: 'POST', body: JSON.stringify({ subject: version, note }) }),
  decide: (id: number, decision: 'approve' | 'reject'): Promise<ApprovalView> =>
    config.mock ? mock.decide(id, decision) : call(`/api/v1/approvals/${id}/${decision}`, { method: 'POST' }),
  devices: (): Promise<DeviceView[]> => (config.mock ? mock.devices() : call('/ingest/v1/admin/devices')),
  rotateDevice: (id: string): Promise<{ deviceId: string; apiKey: string }> =>
    config.mock ? Promise.resolve({ deviceId: id, apiKey: 'sample-key-shown-once' }) : call(`/ingest/v1/admin/devices/${encodeURIComponent(id)}/rotate`, { method: 'POST' }),
  disableDevice: (id: string): Promise<unknown> =>
    config.mock ? mock.disableDevice(id) : call(`/ingest/v1/admin/devices/${encodeURIComponent(id)}/disable`, { method: 'POST' }),
  audit: (): Promise<AuditView[]> => (config.mock ? mock.audit() : call('/api/v1/audit?limit=100')),
  settings: (): Promise<SettingView[]> => (config.mock ? mock.settings() : call('/api/v1/admin/settings')),
  updateSetting: (key: string, value: string): Promise<SettingView> =>
    config.mock ? mock.updateSetting(key, value) : call(`/api/v1/admin/settings/${encodeURIComponent(key)}`, { method: 'PUT', body: JSON.stringify({ value }) }),
  jobs: (): Promise<JobsView> => (config.mock ? mock.jobs() : call('/api/v1/admin/jobs')),
  runJob: (name: string): Promise<unknown> =>
    config.mock ? mock.runJob(name) : call(`/api/v1/admin/jobs/${encodeURIComponent(name)}/run`, { method: 'POST' }),
  connectors: (): Promise<ConnectorView[]> => (config.mock ? mock.connectors() : call('/api/v1/admin/connectors')),
  documents: (entityType: string, entityId: string): Promise<DocumentView[]> =>
    config.mock ? mock.documents(entityId) : call(`/api/v1/documents?entityType=${entityType}&entityId=${encodeURIComponent(entityId)}`),
  uploadDocument: async (entityType: string, entityId: string, file: File): Promise<DocumentView> => {
    if (config.mock) return mock.uploadDocument(entityId, file.name, file.size);
    const body = new FormData();
    body.append('file', file);
    const headers = new Headers();
    const token = accessToken();
    if (token) headers.set('Authorization', `Bearer ${token}`);
    const res = await fetch(`/api/v1/documents?entityType=${entityType}&entityId=${encodeURIComponent(entityId)}`, { method: 'POST', body, headers });
    if (!res.ok) throw new ApiError(res.status, res.status === 400 ? 'Allowed: pdf, png, jpg, txt, csv up to 10 MB' : `${res.status} ${res.statusText}`);
    return (await res.json()) as DocumentView;
  },
  openDocument: async (d: DocumentView): Promise<void> => {
    if (config.mock) return;
    const headers = new Headers();
    const token = accessToken();
    if (token) headers.set('Authorization', `Bearer ${token}`);
    const res = await fetch(`/api/v1/documents/${d.id}/content`, { headers });
    if (!res.ok) throw new ApiError(res.status, `${res.status} ${res.statusText}`);
    const url = URL.createObjectURL(await res.blob());
    const a = document.createElement('a');
    a.href = url;
    a.download = d.filename;
    a.click();
    URL.revokeObjectURL(url);
  },
  /** Reporting & Export: fetches a CSV with the bearer token and hands it to the browser as a download. */
  download: async (report: 'alerts' | 'comparison' | 'audit', hours = 24): Promise<void> => {
    let blob: Blob;
    if (config.mock) {
      blob = new Blob(['sample,export\r\n'], { type: 'text/csv' });
    } else {
      const headers = new Headers();
      const token = accessToken();
      if (token) headers.set('Authorization', `Bearer ${token}`);
      const res = await fetch(`/api/v1/reports/${report}.csv?hours=${hours}`, { headers });
      if (!res.ok) throw new ApiError(res.status, `${res.status} ${res.statusText}`);
      blob = await res.blob();
    }
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `uc34-${report}.csv`;
    a.click();
    URL.revokeObjectURL(url);
  },
};
