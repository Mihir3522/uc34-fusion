import { useState } from 'react';
import { Bar, BarChart, CartesianGrid, Cell, LabelList, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { api } from '../api';
import { t } from '../i18n';
import { fmt, pct, usePoll } from '../components/ui';
import type { MethodResult } from '../types';

const METHODS = [
  { key: 'threshold', label: 'Threshold baseline (today)', color: 'var(--series-threshold)' },
  { key: 'threshold_tuned', label: 'Tuned thresholds (5 s debounce)', color: 'var(--series-tuned)' },
  { key: 'fusion', label: 'Multisensor fusion', color: 'var(--series-fusion)' },
] as const;

function MethodTable({ rows }: { rows: { label: string; color: string; m: MethodResult }[] }) {
  return (
    <table>
      <thead><tr><th>Method</th><th className="num">Alarms</th><th className="num">False alarms / asset / day</th><th className="num">Precision</th><th className="num">Recall</th><th className="num">F1</th><th className="num">Mean detection delay</th></tr></thead>
      <tbody>
        {rows.map(({ label, color, m }) => (
          <tr key={label}>
            <td><span style={{ display: 'inline-block', width: 10, height: 10, borderRadius: 3, background: color, marginRight: 8 }} />{label}</td>
            <td className="num">{m.alarms.toLocaleString()}</td>
            <td className="num">{fmt(m.falseAlarmsPerAssetPerDay, 1)}</td>
            <td className="num">{pct(m.precision)}</td>
            <td className="num">{pct(m.recall)}</td>
            <td className="num"><b>{fmt(m.f1, 2)}</b></td>
            <td className="num">{m.meanDetectionDelayS == null ? '—' : `${fmt(m.meanDetectionDelayS, 0)} s`}</td>
          </tr>
        ))}
      </tbody>
    </table>
  );
}

export default function Comparison() {
  const [hours, setHours] = useState(1);
  const live = usePoll(() => api.comparison(hours), 10000, [hours]);
  const ev = usePoll(api.evaluation, 60000);
  const r = ev.data;
  const bars = r ? METHODS.map((m) => ({ name: m.label, value: r.methods[m.key].falseAlarmsPerAssetPerDay, color: m.color })) : [];

  return (
    <>
      <div className="page-head">
        <div>
          <h1>{t('nav.comparison')}</h1>
          <div className="sub">DOM-06 · same assets, same period, same ground truth</div>
        </div>
        <button className="btn" onClick={() => api.download('comparison', hours)}>{t('btn.export')}</button>
      </div>

      {r && (
        <>
          <h2>Hold-out evaluation · {r.assets} assets · {r.testHours} h unseen data · model {r.modelVersion}</h2>
          <div className="grid kpis">
            <div className="card kpi"><div className="label">False alarms reduced</div><div className="big-delta">{fmt(r.falseAlarmReductionPct, 1)}%</div><div className="hint">target ≥ 50%</div></div>
            <div className="card kpi"><div className="label">Anomaly detection F1</div><div className="value">{fmt(r.methods.fusion.f1, 2)}</div><div className="hint">baseline {fmt(r.methods.threshold.f1, 2)} · target ≥ 0.70</div></div>
            <div className="card kpi"><div className="label">Mode accuracy</div><div className="value">{pct(r.modeAccuracy, 1)}</div><div className="hint">idle / load / transit · target ≥ 90%</div></div>
            <div className="card kpi"><div className="label">Faults detected earlier by</div><div className="value">{fmt((r.methods.threshold.meanDetectionDelayS ?? 0) - (r.methods.fusion.meanDetectionDelayS ?? 0), 0)} s</div><div className="hint">vs threshold baseline (mean)</div></div>
          </div>
          <div className="grid two">
            <div className="card">
              <h2>False alarms per asset per day</h2>
              <div style={{ height: 200 }}>
                <ResponsiveContainer>
                  <BarChart data={bars} layout="vertical" margin={{ left: 10, right: 60 }} barCategoryGap={14}>
                    <CartesianGrid horizontal={false} />
                    <XAxis type="number" tickLine={false} axisLine={false} />
                    <YAxis type="category" dataKey="name" width={200} tickLine={false} axisLine={false} />
                    <Tooltip cursor={{ fill: '#ffffff08' }} content={({ active, payload }) => active && payload?.length ? <div className="tt">{payload[0].payload.name}<br /><b>{fmt(payload[0].payload.value, 1)}</b> false alarms / asset / day</div> : null} />
                    <Bar dataKey="value" radius={[0, 4, 4, 0]} minPointSize={3} isAnimationActive={false}>
                      {bars.map((b) => <Cell key={b.name} fill={b.color} />)}
                      <LabelList dataKey="value" position="right" formatter={(v: number) => fmt(v, 1)} style={{ fill: 'var(--text-primary)' }} />
                    </Bar>
                  </BarChart>
                </ResponsiveContainer>
              </div>
              <div className="sub">The tuned baseline raises almost no false alarms only because it misses {pct(1 - r.methods.threshold_tuned.recall)} of faults.</div>
            </div>
            <div className="card">
              <h2>Faults detected by type</h2>
              <table>
                <thead><tr><th>Fault</th>{METHODS.map((m) => <th key={m.key} className="num">{m.label.split(' (')[0]}</th>)}</tr></thead>
                <tbody>
                  {Object.entries(r.recallByFaultType).map(([ft, v]) => (
                    <tr key={ft}><td style={{ textTransform: 'capitalize' }}>{ft.replace('_', ' ')}</td>{METHODS.map((m) => <td key={m.key} className="num">{v[m.key]}</td>)}</tr>
                  ))}
                </tbody>
              </table>
              <div className="sub" style={{ marginTop: 10 }}>Window-level F1 {fmt(r.windowLevel.f1, 2)} · median lowest health during a fault {fmt(r.healthIndexMinDuringFaults.median, 0)}</div>
            </div>
          </div>
          <div className="card" style={{ marginBottom: 22 }}>
            <MethodTable rows={METHODS.map((m) => ({ label: m.label, color: m.color, m: r.methods[m.key] }))} />
          </div>
        </>
      )}
      {ev.error && !r && <div className="card sub" style={{ marginBottom: 22 }}>Hold-out evaluation is still running on the fusion engine…</div>}

      <div className="page-head">
        <h2 style={{ margin: 0 }}>Live system · last {hours} h</h2>
        <div className="seg">{[1, 6, 24].map((h) => <button key={h} className={hours === h ? 'on' : ''} onClick={() => setHours(h)}>{h} h</button>)}</div>
      </div>
      {live.data && (
        <div className="grid" style={{ gridTemplateColumns: 'minmax(0, 2fr) minmax(260px, 1fr)' }}>
          <div className="card">
            <MethodTable rows={[
              { label: 'Threshold baseline', color: 'var(--series-threshold)', m: live.data.result.threshold },
              { label: 'Multisensor fusion', color: 'var(--series-fusion)', m: live.data.result.fusion },
            ]} />
            <div className="sub" style={{ marginTop: 10 }}>
              Reduction: <b>{live.data.result.falseAlarmReductionPct == null ? '—' : `${fmt(live.data.result.falseAlarmReductionPct, 1)}%`}</b> ·
              alert latency mean {live.data.meanAlertLatencyMs == null ? '—' : `${fmt(live.data.meanAlertLatencyMs / 1000, 1)} s`} /
              max {live.data.maxAlertLatencyMs == null ? '—' : `${fmt(live.data.maxAlertLatencyMs / 1000, 1)} s`} (target ≤ 5 s)
            </div>
          </div>
          <div className="card">
            <h2>Where threshold alarms come from</h2>
            <table><tbody>
              {Object.entries(live.data.thresholdBySensor).sort((a, b) => b[1] - a[1]).map(([s, n]) => (
                <tr key={s}><td style={{ textTransform: 'capitalize' }}>{s}</td><td className="num">{n.toLocaleString()}</td></tr>
              ))}
            </tbody></table>
          </div>
        </div>
      )}
    </>
  );
}
