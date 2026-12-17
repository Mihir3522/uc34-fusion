import { Link } from 'react-router-dom';
import { api } from '../api';
import { StatusPill, fmt, hiColor, usePoll } from '../components/ui';

export default function Fleet() {
  const { data, error } = usePoll(api.assets, 2000);
  const assets = data ?? [];
  const withHi = assets.filter((a) => a.healthIndex != null);
  const avg = withHi.length ? withHi.reduce((s, a) => s + (a.healthIndex ?? 0), 0) / withHi.length : null;
  const critical = assets.filter((a) => a.status === 'CRITICAL').length;
  const watch = assets.filter((a) => a.status === 'WATCH').length;
  const alerts = assets.reduce((s, a) => s + a.activeAlerts, 0);

  return (
    <>
      <div className="page-head">
        <div>
          <h1>Fleet health</h1>
          <div className="sub">Live fused health index per asset · updates every 2 s</div>
        </div>
        {error && <span className="error">Connection problem: {error}</span>}
      </div>
      <div className="grid kpis">
        <div className="card kpi"><div className="label">Assets with health index</div><div className="value">{withHi.length}<span className="sub"> / {assets.length}</span></div></div>
        <div className="card kpi"><div className="label">Fleet average health</div><div className="value" style={{ color: hiColor(avg) }}>{fmt(avg, 0)}</div></div>
        <div className="card kpi"><div className="label">Critical · Watch</div><div className="value"><span style={{ color: 'var(--critical)' }}>{critical}</span> · <span style={{ color: 'var(--warning)' }}>{watch}</span></div></div>
        <div className="card kpi"><div className="label">Open explained alerts</div><div className="value">{alerts}</div><div className="hint">one per fault episode</div></div>
      </div>
      <div className="grid fleet">
        {assets.map((a) => (
          <Link key={a.assetId} to={`/assets/${a.assetId}`} className="card tile" aria-label={`${a.assetId} health ${fmt(a.healthIndex, 0)}`}>
            <div className="row"><span className="id">{a.assetId}</span><StatusPill status={a.status} /></div>
            <div className="hi" style={{ color: hiColor(a.healthIndex) }}>{fmt(a.healthIndex, 0)}<small> / 100</small></div>
            <div className="hibar"><div style={{ width: `${a.healthIndex ?? 0}%`, background: hiColor(a.healthIndex) }} /></div>
            <div className="meta">
              {a.mode && <span className="mode">{a.mode}</span>}
              <span>{a.name}</span>
            </div>
            {a.activeAlerts > 0 && <div className="meta" style={{ marginTop: 6, color: 'var(--critical)' }}>◆ {a.activeAlerts} open alert{a.activeAlerts > 1 ? 's' : ''}</div>}
          </Link>
        ))}
        {!assets.length && !error && <div className="empty">Loading fleet…</div>}
      </div>
    </>
  );
}
