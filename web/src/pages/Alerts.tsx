import { useState } from 'react';
import { api } from '../api';
import { t } from '../i18n';
import { matches, usePoll } from '../components/ui';
import AlertCard from './AlertCard';

const FILTERS = [['', 'All'], ['OPEN', 'Open'], ['ACKNOWLEDGED', 'Acknowledged'], ['RESOLVED', 'Resolved']] as const;
const PERIODS = [['', 'Any time'], ['1', 'Last hour'], ['24', 'Last 24 hours'], ['168', 'Last 7 days']] as const;
const SENSORS = [['vibration', 'Vibration'], ['temperature', 'Bearing temperature'], ['current', 'Motor current'], ['pressure', 'Pressure']] as const;

export default function Alerts({ roles }: { roles: string[] }) {
  const [status, setStatus] = useState('');
  const [f, setF] = useState({ q: '', severity: '', asset: '', driver: '', hours: '' });
  const { data, error, reload } = usePoll(() => api.alerts({ status: status || undefined }), 3000, [status]);
  const assets = [...new Set((data ?? []).map((a) => a.assetId))].sort();
  const since = f.hours ? Date.now() - Number(f.hours) * 3600_000 : 0;
  const shown = (data ?? []).filter((a) => (!f.severity || a.severity === f.severity) && (!f.asset || a.assetId === f.asset)
    && (!f.driver || a.primaryDriver === f.driver) && new Date(a.createdAt).getTime() >= since
    && matches(f.q, a.assetId, a.explanation, a.hypothesis, a.note, a.acknowledgedBy, a.resolvedBy));
  const filtered = Object.values(f).some(Boolean);
  return (
    <>
      <div className="page-head">
        <div>
          <h1>{t('alerts.title')}</h1>
          <div className="sub">{t('alerts.sub')}</div>
        </div>
        <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap' }}>
          <div className="seg" role="group" aria-label="Filter by status">
            {FILTERS.map(([v, l]) => <button key={v} className={status === v ? 'on' : ''} onClick={() => setStatus(v)}>{l}</button>)}
          </div>
          <button className="btn" onClick={() => api.download('alerts')}>{t('btn.export')}</button>
        </div>
      </div>
      <div className="filters">
        <label className="grow">Search<input type="search" placeholder="Asset, cause, note or person" value={f.q} onChange={(e) => setF({ ...f, q: e.target.value })} /></label>
        <label>Severity
          <select value={f.severity} onChange={(e) => setF({ ...f, severity: e.target.value })}>
            <option value="">Any</option><option value="CRITICAL">Critical</option><option value="MAJOR">Major</option><option value="MINOR">Minor</option>
          </select>
        </label>
        <label>Asset
          <select value={f.asset} onChange={(e) => setF({ ...f, asset: e.target.value })}>
            <option value="">All assets</option>
            {assets.map((a) => <option key={a} value={a}>{a}</option>)}
          </select>
        </label>
        <label>Main driver
          <select value={f.driver} onChange={(e) => setF({ ...f, driver: e.target.value })}>
            <option value="">Any sensor</option>
            {SENSORS.map(([v, l]) => <option key={v} value={v}>{l}</option>)}
          </select>
        </label>
        <label>Raised
          <select value={f.hours} onChange={(e) => setF({ ...f, hours: e.target.value })}>
            {PERIODS.map(([v, l]) => <option key={v} value={v}>{l}</option>)}
          </select>
        </label>
        {filtered && <button className="btn" onClick={() => setF({ q: '', severity: '', asset: '', driver: '', hours: '' })}>Clear filters</button>}
        {data && <span className="count">{shown.length} of {data.length} alerts</span>}
      </div>
      {error && <div className="error">{error}</div>}
      {shown.map((a) => <AlertCard key={a.id} a={a} roles={roles} onChange={reload} />)}
      {data && !data.length && <div className="card empty">No alerts — the fleet is operating normally.</div>}
      {data && data.length > 0 && !shown.length && <div className="card empty">No alert matches these filters.</div>}
    </>
  );
}
