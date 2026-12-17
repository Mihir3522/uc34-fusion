import { Link } from 'react-router-dom';
import { api } from '../api';
import { t } from '../i18n';
import { DriverBar, SeverityPill, ago } from '../components/ui';
import type { AlertView } from '../types';

export default function AlertCard({ a, roles, onChange }: { a: AlertView; roles: string[]; onChange: () => void }) {
  const canAck = a.status === 'OPEN' && roles.some((r) => ['OPERATOR', 'RELIABILITY_ENGINEER', 'ADMIN'].includes(r));
  const canResolve = a.status !== 'RESOLVED' && roles.some((r) => ['RELIABILITY_ENGINEER', 'ADMIN'].includes(r));
  const act = async (fn: (id: number, note?: string) => Promise<unknown>, ask: string) => {
    const note = window.prompt(ask) ?? undefined;
    await fn(a.id, note);
    onChange();
  };
  return (
    <div className={`card alert sev-${a.severity}`}>
      <div>
        <div className="title">
          <SeverityPill severity={a.severity} />
          <Link to={`/assets/${a.assetId}`} style={{ fontFamily: 'var(--mono)' }}>{a.assetId}</Link>
          <span className="mode">{a.mode}</span>
          <span className="sub">#{a.id} · {a.status}{a.active ? ' · condition active' : ' · condition cleared'}</span>
        </div>
        <div className="expl">{a.explanation}</div>
        <DriverBar drivers={a.drivers} />
        <div className="facts" style={{ marginTop: 10 }}>
          <span>Raised {ago(a.createdAt)}</span>
          <span>Grouped windows: {a.occurrences}</span>
          {a.reopenCount > 0 && <span>Re-opened {a.reopenCount}× (suppressed duplicates)</span>}
          <span>Lowest health: {a.minHealth.toFixed(0)}</span>
          <span>Detection latency: {(a.latencyMs / 1000).toFixed(1)} s</span>
          {a.acknowledgedBy && <span>Ack: {a.acknowledgedBy}</span>}
          {a.note && <span>Note: “{a.note}”</span>}
        </div>
      </div>
      <div className="actions">
        <button className="btn primary" disabled={!canAck} onClick={() => act(api.acknowledge, 'Acknowledge note (optional)')}>{t('btn.ack')}</button>
        <button className="btn" disabled={!canResolve} onClick={() => act(api.resolve, 'Resolution note')}>{t('btn.resolve')}</button>
      </div>
    </div>
  );
}
