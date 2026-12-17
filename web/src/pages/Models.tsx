import { useState } from 'react';
import { api } from '../api';
import { fmt, pct, usePoll } from '../components/ui';

export default function Models({ roles }: { roles: string[] }) {
  const { data, error, reload } = usePoll(api.models, 10000);
  const [msg, setMsg] = useState<string | null>(null);
  const canTrain = roles.some((r) => ['RELIABILITY_ENGINEER', 'ADMIN'].includes(r));
  return (
    <>
      <div className="page-head">
        <div>
          <h1>Models</h1>
          <div className="sub">Per-asset × per-mode fusion models · versioned in the model registry (MinIO)</div>
        </div>
        <button className="btn primary" disabled={!canTrain} onClick={async () => {
          const j = await api.train();
          setMsg(`Training job ${j.jobId} ${j.status.toLowerCase()} — the new version activates when evaluation finishes.`);
        }}>Retrain from history</button>
      </div>
      {msg && <div className="card sub" style={{ marginBottom: 12 }}>{msg}</div>}
      {error && <div className="error">{error}</div>}
      <div className="card">
        <table>
          <thead><tr><th>Version</th><th>Created</th><th>By</th><th className="num">F1</th><th className="num">False-alarm reduction</th><th className="num">Mode accuracy</th><th /></tr></thead>
          <tbody>
            {data?.slice().reverse().map((m) => (
              <tr key={m.version}>
                <td style={{ fontFamily: 'var(--mono)' }}>{m.version}{m.active && <span className="mode" style={{ marginLeft: 8, color: 'var(--good)' }}>● active</span>}</td>
                <td>{new Date(m.createdAt * 1000).toLocaleString()}</td>
                <td>{m.trainedBy}</td>
                <td className="num">{fmt(m.metrics?.methods?.fusion?.f1, 2)}</td>
                <td className="num">{m.metrics?.falseAlarmReductionPct == null ? '—' : `${fmt(m.metrics.falseAlarmReductionPct, 1)}%`}</td>
                <td className="num">{pct(m.metrics?.modeAccuracy, 1)}</td>
                <td className="num">{!m.active && canTrain && <button className="btn" onClick={() => api.activate(m.version).then(reload)}>Activate</button>}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </>
  );
}
