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

export interface Me {
  username: string;
  roles: string[];
}
