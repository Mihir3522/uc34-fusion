import { useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api';
import { t } from '../i18n';
import { StatusPill, fmt, hiColor, hiFill, matches, usePoll } from '../components/ui';

export default function Fleet() {
  const { data, error } = usePoll(api.assets, 2000);
  const assets = data ?? [];
  const withHi = assets.filter((a) => a.healthIndex != null);
  const avg = withHi.length ? withHi.reduce((s, a) => s + (a.healthIndex ?? 0), 0) / withHi.length : null;
  const critical = assets.filter((a) => a.status === 'CRITICAL').length;
  const watch = assets.filter((a) => a.status === 'WATCH').length;
  const alerts = assets.reduce((s, a) => s + a.activeAlerts, 0);
  const [f, setF] = useState({ q: '', type: '', mode: '', status: '', alertsOnly: false });
  const types = [...new Set(assets.map((a) => a.assetType))].sort();
  const shown = assets.filter((a) => matches(f.q, a.assetId, a.name, a.site)
    && (!f.type || a.assetType === f.type) && (!f.mode || a.mode === f.mode)
    && (!f.status || a.status === f.status) && (!f.alertsOnly || a.activeAlerts > 0));
  const filtered = shown.length !== assets.length;

  return (
    <>
      <div className="page-head">
        <div>
          <h1>{t('nav.fleet')}</h1>
          <div className="sub">{t('fleet.sub')}</div>
        </div>
        {error && <span className="error">Connection problem: {error}</span>}
      </div>
      <div className="grid kpis">
        <div className="card kpi"><div className="label">{t('kpi.assets')}</div><div className="value">{withHi.length}<span className="sub"> / {assets.length}</span></div></div>
        <div className="card kpi"><div className="label">{t('kpi.avg')}</div><div className="value" style={{ color: hiColor(avg) }}>{fmt(avg, 0)}</div></div>
        <div className="card kpi"><div className="label">{t('kpi.critwatch')}</div><div className="value"><span style={{ color: 'var(--critical-text)' }}>{critical}</span> · <span style={{ color: 'var(--warning-text)' }}>{watch}</span></div></div>
        <div className="card kpi"><div className="label">{t('kpi.open')}</div><div className="value">{alerts}</div><div className="hint">one per fault episode</div></div>
      </div>
      <div className="filters">
        <label className="grow">Search<input type="search" placeholder="Asset id, name or site" value={f.q} onChange={(e) => setF({ ...f, q: e.target.value })} /></label>
        <label>Type
          <select value={f.type} onChange={(e) => setF({ ...f, type: e.target.value })}>
            <option value="">All types</option>
            {types.map((x) => <option key={x} value={x}>{x.replaceAll('_', ' ').toLowerCase()}</option>)}
          </select>
        </label>
        <label>Mode
          <select value={f.mode} onChange={(e) => setF({ ...f, mode: e.target.value })}>
            <option value="">Any mode</option><option value="idle">Idle</option><option value="load">Load</option><option value="transit">Transit</option>
          </select>
        </label>
        <label>Health
          <select value={f.status} onChange={(e) => setF({ ...f, status: e.target.value })}>
            <option value="">Any status</option><option value="GOOD">Good</option><option value="WATCH">Watch</option><option value="CRITICAL">Critical</option><option value="STALE">Stale</option>
          </select>
        </label>
        <label style={{ flexDirection: 'row', alignItems: 'center', gap: 6, paddingBottom: 8 }}>
          <input type="checkbox" checked={f.alertsOnly} onChange={(e) => setF({ ...f, alertsOnly: e.target.checked })} />With open alerts
        </label>
        {filtered && <button className="btn" onClick={() => setF({ q: '', type: '', mode: '', status: '', alertsOnly: false })}>Clear filters</button>}
        <span className="count">{shown.length} of {assets.length} assets</span>
      </div>
      <div className="grid fleet">
        {shown.map((a) => (
          <Link key={a.assetId} to={`/assets/${a.assetId}`} className="card tile" aria-label={`${a.assetId} health ${fmt(a.healthIndex, 0)}`}>
            <div className="row"><span className="id">{a.assetId}</span><StatusPill status={a.status} /></div>
            <div className="hi" style={{ color: hiColor(a.healthIndex) }}>{fmt(a.healthIndex, 0)}<small> / 100</small></div>
            <div className="hibar"><div style={{ width: `${a.healthIndex ?? 0}%`, background: hiFill(a.healthIndex) }} /></div>
            <div className="meta">
              {a.mode && <span className="mode">{a.mode}</span>}
              <span>{a.name}</span>
            </div>
            {a.activeAlerts > 0 && <div className="meta" style={{ marginTop: 6, color: 'var(--critical-text)' }}>◆ {a.activeAlerts} open alert{a.activeAlerts > 1 ? 's' : ''}</div>}
          </Link>
        ))}
        {!assets.length && !error && <div className="empty">Loading fleet…</div>}
        {assets.length > 0 && !shown.length && <div className="empty">No asset matches these filters.</div>}
      </div>
    </>
  );
}
