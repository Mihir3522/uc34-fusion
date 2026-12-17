export type Mode = 'idle' | 'load' | 'transit';
export type Sensor = 'vibration' | 'temperature' | 'current' | 'pressure';

export interface AssetView {
  assetId: string;
  name: string;
  assetType: string;
  site: string;
  mode: Mode | null;
  modeConfidence: number | null;
  healthIndex: number | null;
  scoreRatio: number | null;
  anomalous: boolean | null;
  contributions: Partial<Record<Sensor, number>>;
  sensors: Record<string, number | null>;
  modelVersion: string | null;
  windowEnd: string | null;
  activeAlerts: number;
  status: 'GOOD' | 'WATCH' | 'CRITICAL' | 'STALE' | 'NO_DATA';
}

export interface HealthPoint {
  ts: string;
  healthIndex: number;
  scoreRatio: number;
  mode: Mode;
  anomalous: boolean;
}

export interface AlertView {
  id: number;
  assetId: string;
  status: 'OPEN' | 'ACKNOWLEDGED' | 'RESOLVED';
  active: boolean;
  severity: 'MINOR' | 'MAJOR' | 'CRITICAL';
  mode: Mode;
  primaryDriver: Sensor;
  drivers: Partial<Record<Sensor, number>>;
  explanation: string;
  hypothesis: string | null;
  triggerWindowEnd: string;
  createdAt: string;
  lastSeenAt: string;
  clearedAt: string | null;
  occurrences: number;
  reopenCount: number;
  peakRatio: number;
  minHealth: number;
  latencyMs: number;
  acknowledgedBy: string | null;
  resolvedBy: string | null;
  note: string | null;
}

export interface MethodResult {
  alarms: number;
  falseAlarms: number;
  faults?: number;
  events?: number;
  detected?: number;
  detectedEvents?: number;
  precision: number;
  recall: number;
  f1: number;
  falseAlarmsPerAssetPerDay: number;
  meanDetectionDelayS: number | null;
}

export interface LiveComparison {
  from: string;
  to: string;
  result: { threshold: MethodResult; fusion: MethodResult; falseAlarmReductionPct: number | null; assets: number; days: number };
  perAsset: { assetId: string; thresholdAlarms: number; fusionAlerts: number; faults: number }[];
  thresholdBySensor: Record<string, number>;
  meanAlertLatencyMs: number | null;
  maxAlertLatencyMs: number | null;
}

export interface EvaluationReport {
  testHours: number;
  trainHours: number;
  assets: number;
  modelVersion: string;
  methods: { fusion: MethodResult; threshold: MethodResult; threshold_tuned: MethodResult };
  falseAlarmReductionPct: number;
  modeAccuracy: number;
  windowLevel: { precision: number; recall: number; f1: number };
  recallByFaultType: Record<string, Record<string, string>>;
  healthIndexMinDuringFaults: { median: number };
}

export interface ModelInfo {
  version: string;
  createdAt: number;
  trainedBy: string;
  active: boolean;
  metrics?: Partial<EvaluationReport>;
}

export interface RoleInfo {
  role: string;
  title: string;
  responsibilities: string[];
  permissions: string[];
}

export interface Me {
  username: string;
  firstName?: string;
  lastName?: string;
  email?: string;
  roles: string[];
  roleDetails?: RoleInfo[];
  /** Custom roles held, and every permission the user has from built-in and custom roles together. */
  customRoles?: string[];
  permissions?: string[];
  sessionExpiresAt?: string | null;
}

export interface CustomRole {
  name: string;
  title: string;
  description: string;
  permissions: string[];
  createdBy?: string;
  users: string[];
}

export interface CustomRoles {
  permissions: { code: string; label: string }[];
  roles: CustomRole[];
}

export interface ReportInfo {
  id: string;
  title: string;
  description: string;
  columns: string[];
  filters: ('period' | 'asset' | 'severity' | 'status')[];
}

export interface ReportResult {
  id: string;
  title: string;
  columns: string[];
  rows: (string | number | boolean | null)[][];
  from: string;
  to: string;
  generatedAt: string;
}

export interface ReportQuery {
  from?: string;
  to?: string;
  asset?: string;
  severity?: string;
  status?: string;
}

export interface UserView {
  id: string;
  username: string;
  firstName: string;
  lastName: string;
  email: string;
  enabled: boolean;
  roles: string[];
}

export interface NotificationView {
  id: number;
  ts: string;
  assetId: string;
  alertId: number | null;
  severity: string;
  message: string;
  webhookStatus: string;
}

export interface ApprovalView {
  id: number;
  requestType: string;
  subject: string;
  status: 'PENDING' | 'APPROVED' | 'REJECTED';
  requestedBy: string;
  requestedAt: string;
  decidedBy: string | null;
  decidedAt: string | null;
  note: string | null;
}

export interface DeviceView {
  deviceId: string;
  assetId: string;
  enabled: boolean;
  createdAt: string;
  lastSeenAt: string | null;
}

export interface AuditView {
  id: number;
  ts: string;
  actor: string;
  action: string;
  entityType: string | null;
  entityId: string | null;
  details: string | null;
}

export interface SettingView {
  key: string;
  value: string;
  defaultValue: string;
  type: 'INT' | 'BOOL';
  min: number;
  max: number;
  description: string;
  editable: boolean;
}

export interface JobRunView {
  id: number;
  jobName: string;
  triggeredBy: string;
  startedAt: string;
  status: string;
  detail: string | null;
}

export interface JobsView {
  jobs: Record<string, string>;
  runs: JobRunView[];
}

export interface ConnectorView {
  name: string;
  direction: string;
  endpoint: string;
  enabled: boolean;
  description: string;
}

export interface DocumentView {
  id: number;
  entityType: string;
  entityId: string;
  filename: string;
  contentType: string;
  sizeBytes: number;
  uploadedBy: string;
  uploadedAt: string;
}
