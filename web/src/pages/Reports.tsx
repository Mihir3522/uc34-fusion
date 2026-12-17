import { useEffect, useMemo, useState } from 'react';
import { api } from '../api';
import { t } from '../i18n';
import { matches, usePoll } from '../components/ui';
import type { ReportQuery, ReportResult } from '../types';

const day = (offset: number) => new Date(Date.now() + offset * 86400000).toISOString().slice(0, 10);
const head = (c: string) => c.replaceAll('_', ' ').replace(/^./, (x) => x.toUpperCase());
const cell = (v: string | number | boolean | null) => (v == null ? '—' : typeof v === 'number' ? v.toLocaleString('en-IN') : String(v));

/** Reporting: pick a report, filter it, read it on screen, export it as CSV or print it (save as PDF). */
export default function Reports() {
  const catalogue = usePoll(api.reports, 600000);
  const assets = usePoll(api.assets, 600000);
  const [id, setId] = useState('');
  const [q, setQ] = useState<ReportQuery>({ from: day(-7), to: day(0) });
  const [find, setFind] = useState('');
  const [result, setResult] = useState<ReportResult | null>(null);
  const [busy, setBusy] = useState(false);
  const [msg, setMsg] = useState<string | null>(null);

  const info = catalogue.data?.find((r) => r.id === id) ?? null;
  useEffect(() => {
    if (!id && catalogue.data?.length) setId(catalogue.data[0].id);
  }, [id, catalogue.data]);

  /** Only the filters this report supports are sent. */
  const query = useMemo((): ReportQuery => {
    const f = info?.filters ?? [];
    return {
      from: f.includes('period') ? q.from : undefined, to: f.includes('period') ? q.to : undefined,
      asset: f.includes('asset') ? q.asset : undefined, severity: f.includes('severity') ? q.severity : undefined,
      status: f.includes('status') ? q.status : undefined,
    };
  }, [info, q]);

  const run = async () => {
    if (!info) return;
    setBusy(true);
    setMsg(null);
    try {
      setResult(await api.runReport(info.id, query));
    } catch (e) {
      setResult(null);
      setMsg(`Could not run the report: ${(e as Error).message}`);
    }
    setBusy(false);
  };
  // Run as soon as a report is chosen; filters are applied with the Run button.
  useEffect(() => {
    setResult(null);
    setFind('');
    if (info) void run();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [info?.id]);

  const exportCsv = async () => {
    if (!info) return;
    try {
      await api.exportReport(info.id, query);
    } catch (e) {
      setMsg(`Could not export: ${(e as Error).message}`);
    }
  };
  const shown = result?.rows.filter((r) => matches(find, ...r.map((v) => (v == null ? '' : String(v))))) ?? [];
  const has = (f: string) => info?.filters.includes(f as never) ?? false;

  return (
    <>
      <div className="page-head">
        <div>
          <h1>{t('nav.reports')}</h1>
          <div className="sub">Choose a report, set the filters, then export or print what you see</div>
        </div>
        <div className="no-print" style={{ display: 'flex', gap: 10 }}>
          <button className="btn" disabled={!result} onClick={() => window.print()}>Print / save as PDF</button>
          <button className="btn primary" disabled={!result} onClick={exportCsv}>{t('btn.export')}</button>
        </div>
      </div>
      {catalogue.error && <div className="error">{catalogue.error}</div>}
      <div className="grid report-list">
        {catalogue.data?.map((r) => (
          <button key={r.id} className={`card report-pick ${r.id === id ? 'on' : ''}`} aria-pressed={r.id === id} onClick={() => setId(r.id)}>
            <b>{r.title}</b><span className="sub">{r.description}</span>
          </button>
        ))}
      </div>
      {info && (
        <div className="filters">
          {has('period') && <label>From<input type="date" value={q.from ?? ''} max={q.to} onChange={(e) => setQ({ ...q, from: e.target.value })} /></label>}
          {has('period') && <label>To<input type="date" value={q.to ?? ''} min={q.from} onChange={(e) => setQ({ ...q, to: e.target.value })} /></label>}
          {has('asset') && (
            <label>Asset
              <select value={q.asset ?? ''} onChange={(e) => setQ({ ...q, asset: e.target.value || undefined })}>
                <option value="">All assets</option>
                {assets.data?.map((a) => <option key={a.assetId} value={a.assetId}>{a.assetId} · {a.name}</option>)}
              </select>
            </label>
          )}
          {has('severity') && (
            <label>Severity
              <select value={q.severity ?? ''} onChange={(e) => setQ({ ...q, severity: e.target.value || undefined })}>
                <option value="">Any</option><option value="CRITICAL">Critical</option><option value="MAJOR">Major</option><option value="MINOR">Minor</option>
              </select>
            </label>
          )}
          {has('status') && (
            <label>Status
              <select value={q.status ?? ''} onChange={(e) => setQ({ ...q, status: e.target.value || undefined })}>
                <option value="">Any</option><option value="OPEN">Open</option><option value="ACKNOWLEDGED">Acknowledged</option><option value="RESOLVED">Resolved</option>
              </select>
            </label>
          )}
          <button className="btn primary" disabled={busy} onClick={run}>{busy ? 'Running…' : 'Run report'}</button>
          <label className="grow">Find in results<input type="search" placeholder="Type to narrow the rows shown" value={find} onChange={(e) => setFind(e.target.value)} /></label>
          {result && <span className="count">{shown.length} of {result.rows.length} rows</span>}
        </div>
      )}
      {msg && <div className="card notice error" role="alert">{msg}</div>}
      {result && (
        <div className="card">
          <h2>{result.title}</h2>
          <div className="sub" style={{ marginBottom: 10 }}>
            {has('period') && <>Period {result.from.slice(0, 10)} to {q.to ?? result.to.slice(0, 10)} (UTC) · </>}Generated {result.generatedAt.replace('T', ' ').slice(0, 16)} UTC
          </div>
          <div className="table-wrap">
            <table>
              <thead><tr>{result.columns.map((c) => <th key={c}>{head(c)}</th>)}</tr></thead>
              <tbody>
                {shown.map((r, i) => (
                  // eslint-disable-next-line react/no-array-index-key
                  <tr key={i}>{r.map((v, j) => <td key={result.columns[j]} className={typeof v === 'number' ? 'num' : ''} style={{ whiteSpace: String(v ?? '').length > 60 ? 'normal' : 'nowrap' }}>{cell(v)}</td>)}</tr>
                ))}
              </tbody>
            </table>
            {!shown.length && <div className="empty">{result.rows.length ? 'No rows match what you typed.' : 'Nothing to report for these filters.'}</div>}
          </div>
        </div>
      )}
    </>
  );
}
