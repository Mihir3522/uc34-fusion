import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { CartesianGrid, Line, LineChart, ReferenceLine, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { api } from '../api';
import { DriverBar, SENSOR_UNIT, StatusPill, fmt, hiColor, usePoll } from '../components/ui';
import AlertCard from './AlertCard';
import Documents from './Documents';

const time = (iso: string) => new Date(iso).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' });

export default function AssetDetail({ roles }: { roles: string[] }) {
  const { id = '' } = useParams();
  const [minutes, setMinutes] = useState(30);
  const asset = usePoll(() => api.asset(id), 2000, [id]);
  const health = usePoll(() => api.health(id, minutes), 5000, [id, minutes]);
  const alerts = usePoll(() => api.alerts({ assetId: id }), 3000, [id]);
  const a = asset.data;

  return (
    <>
      <div className="page-head">
        <div>
          <div className="sub"><Link to="/">Fleet</Link> / {id}</div>
          <h1>{a?.name ?? id}</h1>
        </div>
        {a && <StatusPill status={a.status} />}
      </div>
      <div className="grid kpis">
        <div className="card kpi"><div className="label">Health index</div><div className="value" style={{ color: hiColor(a?.healthIndex) }}>{fmt(a?.healthIndex, 0)}</div><div className="hint">0–100 · fused across sensors</div></div>
        <div className="card kpi"><div className="label">Operating mode</div><div className="value" style={{ textTransform: 'capitalize' }}>{a?.mode ?? '—'}</div><div className="hint">confidence {a?.modeConfidence != null ? `${Math.round(a.modeConfidence * 100)}%` : '—'}</div></div>
        <div className="card kpi"><div className="label">Anomaly score</div><div className="value">{fmt(a?.scoreRatio, 2)}<span className="sub"> × limit</span></div><div className="hint">&gt; 1.0 means outside learned normal for this mode</div></div>
        <div className="card kpi"><div className="label">Model</div><div className="value" style={{ fontSize: 15, fontFamily: 'var(--mono)' }}>{a?.modelVersion ?? '—'}</div></div>
      </div>

      <div className="grid two">
        <div className="card">
          <div className="page-head" style={{ marginBottom: 8 }}>
            <h2 style={{ margin: 0 }}>Health index trend</h2>
            <div className="seg">{[30, 120, 720].map((m) => <button key={m} className={minutes === m ? 'on' : ''} onClick={() => setMinutes(m)}>{m < 60 ? `${m} min` : `${m / 60} h`}</button>)}</div>
          </div>
          <div style={{ height: 240 }}>
            <ResponsiveContainer>
              <LineChart data={health.data ?? []} margin={{ top: 8, right: 12, bottom: 0, left: -12 }}>
                <CartesianGrid vertical={false} />
                <XAxis dataKey="ts" tickFormatter={time} minTickGap={60} tickLine={false} axisLine={false} />
                <YAxis domain={[0, 100]} ticks={[0, 50, 80, 100]} tickLine={false} axisLine={false} />
                <ReferenceLine y={50} stroke="#555" strokeDasharray="3 4" />
                <ReferenceLine y={80} stroke="#444" strokeDasharray="3 4" />
                <Tooltip content={({ active, payload }) => active && payload?.length ? (
                  <div className="tt">{time(payload[0].payload.ts)}<br />Health <b>{fmt(payload[0].payload.healthIndex, 0)}</b> · {payload[0].payload.mode}</div>) : null} />
                <Line type="monotone" dataKey="healthIndex" stroke="var(--series-fusion)" strokeWidth={2} dot={false} isAnimationActive={false} />
              </LineChart>
            </ResponsiveContainer>
          </div>
        </div>
        <div className="card">
          <h2>What is driving the score now</h2>
          {a && <DriverBar drivers={a.contributions} />}
          <h2 style={{ marginTop: 22 }}>Latest aligned values (10 s window)</h2>
          <table>
            <tbody>
              {a && Object.entries(a.sensors).map(([k, v]) => (
                <tr key={k}><td style={{ textTransform: 'capitalize' }}>{k}</td><td className="num">{fmt(v, 2)} <span className="sub">{SENSOR_UNIT[k]}</span></td></tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
      <Documents entityType="asset" entityId={id} roles={roles} />
      <h2>Alerts for this asset</h2>
      {alerts.data?.map((al) => <AlertCard key={al.id} a={al} roles={roles} onChange={alerts.reload} />)}
      {alerts.data && !alerts.data.length && <div className="card empty">No alerts for {id}.</div>}
    </>
  );
}
