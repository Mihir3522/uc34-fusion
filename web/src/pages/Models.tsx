import { useState } from 'react';
import { api } from '../api';
import { t } from '../i18n';
import { ago, fmt, pct, usePoll } from '../components/ui';

/** Models + Workflow & Approval: a retrained model goes live only after a second person approves it. */
export default function Models({ roles, username }: { roles: string[]; username: string }) {
  const models = usePoll(api.models, 10000);
  const approvals = usePoll(api.approvals, 5000);
  const [msg, setMsg] = useState<string | null>(null);
  const canAct = roles.some((r) => ['RELIABILITY_ENGINEER', 'ADMIN'].includes(r));
  const pending = new Set((approvals.data ?? []).filter((a) => a.status === 'PENDING').map((a) => a.subject));
  const run = async (fn: () => Promise<unknown>, ok: string) => {
    try {
      await fn();
      setMsg(ok);
    } catch (e) {
      setMsg(`Not done: ${(e as Error).message}`);
    }
    approvals.reload();
    models.reload();
  };

  return (
    <>
      <div className="page-head">
        <div>
          <h1>{t('nav.models')}</h1>
          <div className="sub">Per-asset × per-mode fusion models · a new version goes live only after a second person approves it</div>
        </div>
        <button className="btn primary" disabled={!canAct} onClick={() => run(api.train, 'Training started. The new version appears here when its evaluation finishes; then request its activation.')}>Retrain from history</button>
      </div>
      {msg && <div className="card sub" role="status" style={{ marginBottom: 12 }}>{msg}</div>}
      {models.error && <div className="error">{models.error}</div>}
      <div className="card" style={{ marginBottom: 22 }}>
        <table>
          <thead><tr><th>Version</th><th>Created</th><th>Trained by</th><th className="num">F1</th><th className="num">False-alarm reduction</th><th className="num">Mode accuracy</th><th /></tr></thead>
          <tbody>
            {models.data?.slice().reverse().map((m) => (
              <tr key={m.version}>
                <td style={{ fontFamily: 'var(--mono)' }}>{m.version}{m.active && <span className="mode" style={{ marginLeft: 8, color: 'var(--good)' }}>● active</span>}</td>
                <td>{new Date(m.createdAt * 1000).toLocaleString()}</td>
                <td>{m.trainedBy}</td>
                <td className="num">{fmt(m.metrics?.methods?.fusion?.f1, 2)}</td>
                <td className="num">{m.metrics?.falseAlarmReductionPct == null ? '—' : `${fmt(m.metrics.falseAlarmReductionPct, 1)}%`}</td>
                <td className="num">{pct(m.metrics?.modeAccuracy, 1)}</td>
                <td className="num">
                  {!m.active && canAct && (pending.has(m.version)
                    ? <span className="sub">Awaiting approval</span>
                    : <button className="btn" onClick={() => run(() => api.requestActivation(m.version), `Activation of ${m.version} requested. Another engineer or administrator must approve it.`)}>Request activation</button>)}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <h2>Activation approvals</h2>
      <div className="card">
        <table>
          <thead><tr><th>Model version</th><th>Requested by</th><th>Requested</th><th>Status</th><th>Decided by</th><th /></tr></thead>
          <tbody>
            {approvals.data?.map((a) => {
              const own = a.requestedBy.toLowerCase() === username.toLowerCase();
              return (
                <tr key={a.id}>
                  <td style={{ fontFamily: 'var(--mono)' }}>{a.subject}</td>
                  <td>{a.requestedBy}</td>
                  <td>{ago(a.requestedAt)}</td>
                  <td>{a.status}</td>
                  <td>{a.decidedBy ?? '—'}</td>
                  <td className="num">
                    {a.status === 'PENDING' && canAct && (own
                      ? <span className="sub">Needs a second person</span>
                      : <span style={{ display: 'inline-flex', gap: 8 }}>
                          <button className="btn primary" onClick={() => run(() => api.decide(a.id, 'approve'), `${a.subject} approved and activated.`)}>Approve</button>
                          <button className="btn" onClick={() => run(() => api.decide(a.id, 'reject'), `${a.subject} rejected.`)}>Reject</button>
                        </span>)}
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
        {approvals.data && !approvals.data.length && <div className="empty">No activation requests yet.</div>}
      </div>
    </>
  );
}
