/**
 * Offline demo data for UI development and screenshots only (enabled with window.__UC34__.mock).
 * The evaluation report is the real hold-out result produced by fusion-engine; the live fleet is synthetic.
 */
import report from './mockReport.json';
import type {
  AlertView, ApprovalView, AssetView, AuditView, DeviceView, EvaluationReport, HealthPoint, LiveComparison, Me, ModelInfo, Mode,
  ConnectorView, CustomRoles, DocumentView, JobsView, NotificationView, ReportInfo, ReportQuery, ReportResult, RoleInfo,
  SettingView, UserView,
} from './types';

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

const ROLE_INFO: RoleInfo[] = [
  { role: 'OPERATOR', title: 'Equipment Operator', responsibilities: ['Watch fleet health during the shift', 'Acknowledge alerts and note the action taken', 'Attach inspection photos and reports'],
    permissions: ['View fleet, assets, alerts, comparison', 'Acknowledge alerts', 'Upload documents', 'Export CSV'] },
  { role: 'RELIABILITY_ENGINEER', title: 'Reliability Engineer', responsibilities: ['Diagnose faults from drivers and trends', 'Resolve alerts with a resolution note', 'Retrain models and request or approve activation'],
    permissions: ['Everything an operator can do', 'Resolve alerts', 'Retrain models', 'Request and approve model activation', 'Delete documents'] },
  { role: 'PLANT_MANAGER', title: 'Fleet / Plant Manager', responsibilities: ['Review fleet health and alert load', 'Track false-alarm reduction against the baseline'],
    permissions: ['View fleet, assets, alerts, comparison', 'Export CSV'] },
  { role: 'ADMIN', title: 'Administrator', responsibilities: ['Create users and assign roles', 'Manage devices and their keys', 'Maintain settings, feature flags and jobs', 'Review the audit trail'],
    permissions: ['User management', 'Device management', 'Settings and feature flags', 'Run jobs', 'Audit trail and its export', 'Approve model activation'] },
];
export const roleMatrix = () => delay(ROLE_INFO);
export const me = (): Promise<Me> =>
  delay({ username: 'demo.engineer', firstName: 'Demo', lastName: 'Engineer', email: 'demo.engineer@uc34.local',
    roles: ['OPERATOR', 'RELIABILITY_ENGINEER', 'ADMIN'], roleDetails: ROLE_INFO.filter((r) => r.role !== 'PLANT_MANAGER'),
    customRoles: [], permissions: ['ALERT_ACK', 'ALERT_RESOLVE', 'DOC_UPLOAD', 'DOC_DELETE', 'AUDIT_VIEW'],
    sessionExpiresAt: new Date(Date.now() + 14 * 60_000).toISOString() });
const userList: UserView[] = [
  { id: 'u1', username: 'admin', firstName: 'Demo', lastName: 'Admin', email: 'admin@uc34.local', enabled: true, roles: ['OPERATOR', 'RELIABILITY_ENGINEER', 'PLANT_MANAGER', 'ADMIN'] },
  { id: 'u2', username: 'engineer', firstName: 'Demo', lastName: 'Engineer', email: 'engineer@uc34.local', enabled: true, roles: ['OPERATOR', 'RELIABILITY_ENGINEER'] },
  { id: 'u3', username: 'manager', firstName: 'Demo', lastName: 'Manager', email: 'manager@uc34.local', enabled: true, roles: ['PLANT_MANAGER'] },
  { id: 'u4', username: 'operator', firstName: 'Demo', lastName: 'Operator', email: 'operator@uc34.local', enabled: true, roles: ['OPERATOR'] },
];
export const users = () => delay(userList);
export function createUser(u: { username: string; firstName: string; lastName: string; email: string; roles: string[] }) {
  const user: UserView = { id: `u${userList.length + 1}`, enabled: true, ...u };
  userList.push(user);
  return delay({ user, temporaryPassword: 'Sample-Temp-Pass1' });
}
export function setUserRoles(id: string, roles: string[]) {
  const u = userList.find((x) => x.id === id)!;
  u.roles = roles;
  return delay(u);
}
export function setUserEnabled(id: string, enabled: boolean) {
  const u = userList.find((x) => x.id === id)!;
  u.enabled = enabled;
  return delay(u);
}
export function resetUserPassword(id: string) {
  return delay({ user: userList.find((x) => x.id === id)!, temporaryPassword: 'Sample-Temp-Pass2' });
}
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
  delay([
    { version: 'v20261217-1130', createdAt: t0 / 1000 - 7200, trainedBy: 'bootstrap', active: true, metrics: report as never },
    { version: 'v20261217-1800', createdAt: t0 / 1000, trainedBy: 'demo.engineer', active: false, metrics: report as never },
  ]);

const approvalList: ApprovalView[] = [
  { id: 3, requestType: 'MODEL_ACTIVATION', subject: 'v20261217-1410', status: 'PENDING', requestedBy: 'admin',
    requestedAt: new Date(t0 - 900_000).toISOString(), decidedBy: null, decidedAt: null, note: 'Retrained after sensor recalibration' },
];
export const approvals = () => delay(approvalList);
export function requestActivation(version: string) {
  const a: ApprovalView = { id: approvalList.length + 3, requestType: 'MODEL_ACTIVATION', subject: version, status: 'PENDING',
    requestedBy: 'demo.engineer', requestedAt: new Date().toISOString(), decidedBy: null, decidedAt: null, note: null };
  approvalList.unshift(a);
  return delay(a);
}
export function decide(id: number, decision: 'approve' | 'reject') {
  const a = approvalList.find((x) => x.id === id)!;
  a.status = decision === 'approve' ? 'APPROVED' : 'REJECTED';
  a.decidedBy = 'demo.engineer';
  a.decidedAt = new Date().toISOString();
  return delay(a);
}
export const notifications = (): Promise<NotificationView[]> =>
  delay(alertList.map((a) => ({ id: a.id, ts: a.createdAt, assetId: a.assetId, alertId: a.id, severity: a.severity,
    message: `${a.severity} alert on ${a.assetId}: ${a.explanation}`, webhookStatus: 'NOT_CONFIGURED' })));
const deviceList: DeviceView[] = ids.map((a) => ({ deviceId: `dev-${a}`, assetId: a, enabled: true,
  createdAt: new Date(t0 - 86_400_000).toISOString(), lastSeenAt: new Date(t0).toISOString() }));
export const devices = () => delay(deviceList);
export function disableDevice(id: string) {
  const d = deviceList.find((x) => x.deviceId === id);
  if (d) d.enabled = false;
  return delay({});
}
export const audit = (): Promise<AuditView[]> =>
  delay([
    { id: 12, ts: new Date(t0 - 60_000).toISOString(), actor: 'operator', action: 'alert.acknowledge', entityType: 'alert', entityId: '38', details: '{"assetId":"MOB-04"}' },
    { id: 11, ts: new Date(t0 - 93_000).toISOString(), actor: 'system', action: 'alert.create', entityType: 'alert', entityId: '41', details: '{"assetId":"PMP-07"}' },
    { id: 10, ts: new Date(t0 - 900_000).toISOString(), actor: 'admin', action: 'approval.request', entityType: 'approval', entityId: '3', details: '{"subject":"v20261217-1410"}' },
  ]);
const settingList: SettingView[] = [
  { key: 'alert.k', value: '3', defaultValue: '3', type: 'INT', min: 1, max: 30, description: 'Abnormal windows needed to open an alert', editable: true },
  { key: 'alert.n', value: '5', defaultValue: '5', type: 'INT', min: 1, max: 30, description: 'Out of this many consecutive windows', editable: true },
  { key: 'alert.clearWindows', value: '120', defaultValue: '120', type: 'INT', min: 10, max: 3600, description: 'Normal seconds before the condition clears', editable: true },
  { key: 'alert.cooldownSeconds', value: '600', defaultValue: '600', type: 'INT', min: 0, max: 86400, description: 'Re-open instead of a new alert within seconds', editable: true },
  { key: 'retention.healthDays', value: '30', defaultValue: '30', type: 'INT', min: 1, max: 3650, description: 'Days of health history to keep', editable: true },
  { key: 'retention.alarmDays', value: '30', defaultValue: '30', type: 'INT', min: 1, max: 3650, description: 'Days of threshold alarms and notifications to keep', editable: true },
  { key: 'flag.notifications', value: 'true', defaultValue: 'true', type: 'BOOL', min: 0, max: 1, description: 'Feature flag: create notifications for new alerts', editable: true },
  { key: 'flag.exports', value: 'true', defaultValue: 'true', type: 'BOOL', min: 0, max: 1, description: 'Feature flag: allow CSV exports', editable: true },
  { key: 'flag.integrationEvents', value: 'true', defaultValue: 'true', type: 'BOOL', min: 0, max: 1, description: 'Feature flag: publish alert events for other products', editable: true },
  { key: 'notify.webhookConfigured', value: 'false', defaultValue: 'false', type: 'BOOL', min: 0, max: 1, description: 'Notification webhook configured (set at deployment)', editable: false },
];
export const settings = () => delay(settingList);
export function updateSetting(key: string, value: string) {
  const s = settingList.find((x) => x.key === key)!;
  s.value = value;
  return delay(s);
}
const jobState: JobsView = {
  jobs: { 'retention-purge': 'Daily 02:00 · delete history older than the retention settings', 'daily-summary': 'Daily 08:00 · fleet summary of the last 24 h as a notification' },
  runs: [{ id: 2, jobName: 'daily-summary', triggeredBy: 'schedule', startedAt: new Date(t0 - 5 * 3600e3).toISOString(), status: 'OK', detail: 'Daily summary: 4 fusion alerts and 8,410 threshold alarms in the last 24 h.' },
    { id: 1, jobName: 'retention-purge', triggeredBy: 'schedule', startedAt: new Date(t0 - 11 * 3600e3).toISOString(), status: 'OK', detail: 'deleted health_sample=0 threshold_alarm=0 notification=0 job_run=0' }],
};
export const jobs = () => delay(jobState);
export function runJob(name: string) {
  jobState.runs.unshift({ id: jobState.runs.length + 1, jobName: name, triggeredBy: 'demo.engineer', startedAt: new Date().toISOString(), status: 'OK', detail: 'Sample run' });
  return delay({});
}
export const connectors = (): Promise<ConnectorView[]> =>
  delay([
    { name: 'Alert events', direction: 'Outbound', endpoint: 'Kafka topic integration.alert-events', enabled: true, description: 'Alert opened, acknowledged and resolved events (schema uc34.alert-event.v1)' },
    { name: 'Alert webhook', direction: 'Outbound', endpoint: 'NOTIFY_WEBHOOK_URL', enabled: false, description: 'Posts each new alert to a chat or SMS-gateway webhook' },
    { name: 'Generic telemetry', direction: 'Inbound', endpoint: 'POST /ingest/v1/connectors/generic', enabled: true, description: 'One record per timestamp with many signals, as fleet and CAN/GPS gateways send' },
    { name: 'Health and alerts API', direction: 'Outbound', endpoint: 'GET /api/v1/assets, /api/v1/alerts', enabled: true, description: 'REST read access for other products, with a Keycloak token' },
  ]);
const docList: DocumentView[] = [
  { id: 1, entityType: 'asset', entityId: 'PMP-07', filename: 'bearing-inspection-nov.pdf', contentType: 'application/pdf', sizeBytes: 482_113, uploadedBy: 'engineer', uploadedAt: new Date(t0 - 20 * 86_400e3).toISOString() },
];
export const documents = (entityId: string) => delay(docList.filter((d) => d.entityId === entityId));
export function uploadDocument(entityId: string, filename: string, size: number) {
  const d: DocumentView = { id: docList.length + 1, entityType: 'asset', entityId, filename, contentType: 'application/octet-stream', sizeBytes: size, uploadedBy: 'demo.engineer', uploadedAt: new Date().toISOString() };
  docList.unshift(d);
  return delay(d);
}

const customRoleState: CustomRoles = {
  permissions: [
    { code: 'ALERT_ACK', label: 'Acknowledge alerts' }, { code: 'ALERT_RESOLVE', label: 'Resolve alerts' },
    { code: 'DOC_UPLOAD', label: 'Upload documents' }, { code: 'DOC_DELETE', label: 'Delete documents' },
    { code: 'AUDIT_VIEW', label: 'View and export the audit trail' },
  ],
  roles: [{ name: 'SHIFT_SUPERVISOR', title: 'Shift supervisor', description: 'Managers who also close out alerts at shift end', permissions: ['ALERT_ACK', 'ALERT_RESOLVE', 'AUDIT_VIEW'], createdBy: 'admin', users: ['manager'] }],
};
export const customRoles = () => delay(customRoleState);
export function saveCustomRole(r: { name: string; title: string; description: string; permissions: string[] }) {
  const existing = customRoleState.roles.find((x) => x.name === r.name);
  if (existing) Object.assign(existing, r);
  else customRoleState.roles.push({ ...r, createdBy: 'demo.engineer', users: [] });
  return delay(customRoleState);
}
export function deleteCustomRole(name: string) {
  customRoleState.roles = customRoleState.roles.filter((r) => r.name !== name);
  return delay(customRoleState);
}
export function assignCustomRoles(username: string, roles: string[]) {
  customRoleState.roles.forEach((r) => {
    r.users = r.users.filter((u) => u !== username);
    if (roles.includes(r.name)) r.users.push(username);
  });
  return delay(customRoleState);
}

const REPORTS: ReportInfo[] = [
  { id: 'fleet-status', title: 'Fleet health status', description: 'Current health index, operating mode and open alerts for every asset.', columns: ['asset_id', 'name', 'asset_type', 'site', 'mode', 'health_index', 'status', 'unresolved_alerts'], filters: ['asset'] },
  { id: 'alert-register', title: 'Alert register', description: 'Every explained alert raised in the period, with its drivers, latency and who handled it.', columns: ['id', 'asset_id', 'status', 'severity', 'mode', 'primary_driver', 'hypothesis', 'raised_at', 'latency_ms', 'acknowledged_by', 'resolved_by'], filters: ['period', 'asset', 'severity', 'status'] },
  { id: 'alert-summary', title: 'Alert summary by asset', description: 'Alert counts, response times and lowest health per asset in the period.', columns: ['asset_id', 'alerts', 'critical', 'unresolved', 'mean_latency_ms', 'lowest_health'], filters: ['period', 'asset'] },
  { id: 'alarm-load', title: 'Alarm load: thresholds against fusion', description: 'Daily count of fixed-threshold alarms against fused alerts, and the reduction achieved.', columns: ['day', 'threshold_alarms', 'fusion_alerts', 'reduction_pct'], filters: ['period', 'asset'] },
  { id: 'user-activity', title: 'User activity (audit trail)', description: 'Who did what and when: sign-ins, alert actions, role and setting changes, exports.', columns: ['time', 'actor', 'action', 'entity_type', 'entity_id', 'details'], filters: ['period'] },
];
export const reports = () => delay(REPORTS);
export function runReport(id: string, q: ReportQuery): Promise<ReportResult> {
  const info = REPORTS.find((r) => r.id === id) ?? REPORTS[0];
  const list = alertList.filter((a) => (!q.asset || a.assetId === q.asset) && (!q.severity || a.severity === q.severity) && (!q.status || a.status === q.status));
  let rows: ReportResult['rows'];
  if (info.id === 'fleet-status') {
    rows = ids.filter((i) => !q.asset || i === q.asset).map(view).map((a) => [a.assetId, a.name, a.assetType, a.site, a.mode, Math.round((a.healthIndex ?? 0) * 10) / 10, a.status, a.activeAlerts]);
  } else if (info.id === 'alert-register') {
    rows = list.map((a) => [a.id, a.assetId, a.status, a.severity, a.mode, a.primaryDriver, a.hypothesis, a.createdAt.slice(0, 19) + 'Z', a.latencyMs, a.acknowledgedBy, a.resolvedBy]);
  } else if (info.id === 'alert-summary') {
    rows = list.map((a) => [a.assetId, 1, a.severity === 'CRITICAL' ? 1 : 0, a.status === 'RESOLVED' ? 0 : 1, a.latencyMs, a.minHealth]);
  } else if (info.id === 'alarm-load') {
    rows = [[new Date().toISOString().slice(0, 10), 162, list.length, Math.round(1000 * (162 - list.length) / 162) / 10]];
  } else {
    rows = [['2026-12-17T09:41:00Z', 'operator', 'alert.acknowledge', 'alert', '38', '{"assetId":"MOB-04"}'], ['2026-12-17T09:40:00Z', 'admin', 'session.sign-in', 'user', 'admin', '']];
  }
  const now = new Date();
  return delay({ id: info.id, title: info.title, columns: info.columns, rows, from: q.from ?? new Date(now.getTime() - 7 * 86400000).toISOString(), to: q.to ?? now.toISOString(), generatedAt: now.toISOString() });
}
