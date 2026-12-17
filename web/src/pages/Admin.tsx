import { useState } from 'react';
import { api } from '../api';
import { t } from '../i18n';
import { ago, matches, usePoll } from '../components/ui';
import type { SettingView } from '../types';

function SettingRow({ s, onSaved }: { s: SettingView; onSaved: (msg: string) => void }) {
  const [value, setValue] = useState(s.value);
  const save = async (v: string) => {
    try {
      await api.updateSetting(s.key, v);
      onSaved(`${s.key} set to ${v}. It applies within 30 seconds.`);
    } catch (e) {
      onSaved(`${s.key} not changed: ${(e as Error).message}`);
    }
  };
  return (
    <tr>
      <td><label htmlFor={`set-${s.key}`}>{s.description}</label><div className="sub" style={{ fontFamily: 'var(--mono)', fontSize: 11 }}>{s.key}</div></td>
      <td className="num">
        {!s.editable ? (s.value === 'true' ? 'Yes' : 'No') : s.type === 'BOOL' ? (
          <input id={`set-${s.key}`} type="checkbox" checked={value === 'true'} onChange={(e) => { const v = String(e.target.checked); setValue(v); save(v); }} />
        ) : (
          <span style={{ display: 'inline-flex', gap: 8 }}>
            <input id={`set-${s.key}`} type="number" min={s.min} max={s.max} value={value} onChange={(e) => setValue(e.target.value)}
              className="input" style={{ width: 90 }} />
            <button className="btn" disabled={value === s.value} onClick={() => save(value)}>Save</button>
          </span>
        )}
      </td>
    </tr>
  );
}

/** Administration Console (ADMIN): settings and feature flags, jobs, connectors, devices, audit trail. */
export default function Admin() {
  const devices = usePoll(api.devices, 15000);
  const audit = usePoll(api.audit, 10000);
  const settings = usePoll(api.settings, 30000);
  const jobs = usePoll(api.jobs, 15000);
  const connectors = usePoll(api.connectors, 60000);
  const [msg, setMsg] = useState<string | null>(null);
  const [auditFind, setAuditFind] = useState('');
  const [deviceFind, setDeviceFind] = useState('');
  const auditShown = (audit.data ?? []).filter((e) => matches(auditFind, e.actor, e.action, e.entityType, e.entityId, e.details));
  const devicesShown = (devices.data ?? []).filter((d) => matches(deviceFind, d.deviceId, d.assetId, d.enabled ? 'enabled' : 'disabled'));
  const rotate = async (id: string) => {
    if (!window.confirm(`Rotate the key for ${id}? The device stops sending until it has the new key.`)) return;
    const r = await api.rotateDevice(id);
    setMsg(`New key for ${r.deviceId} (shown once, copy it now): ${r.apiKey}`);
  };
  const disable = async (id: string) => {
    if (!window.confirm(`Disable ${id}? Its telemetry will be refused.`)) return;
    await api.disableDevice(id);
    devices.reload();
  };
  const runJob = async (name: string) => {
    try {
      await api.runJob(name);
      setMsg(`${name} finished.`);
    } catch (e) {
      setMsg(`${name} not run: ${(e as Error).message}`);
    }
    jobs.reload();
  };
  return (
    <>
      <div className="page-head">
        <div>
          <h1>{t('nav.admin')}</h1>
          <div className="sub">{t('admin.sub')}</div>
        </div>
        <button className="btn" onClick={() => api.download('audit')}>{t('btn.export')}</button>
      </div>
      {msg && <div className="card" role="status" style={{ marginBottom: 12, wordBreak: 'break-all' }}>{msg}</div>}
      {(devices.error || audit.error) && <div className="error">{devices.error ?? audit.error}</div>}
      <div className="grid two">
        <div className="card">
          <h2>Settings and feature flags</h2>
          <table><tbody>
            {settings.data?.map((s) => <SettingRow key={`${s.key}:${s.value}`} s={s} onSaved={(m) => { setMsg(m); settings.reload(); }} />)}
          </tbody></table>
        </div>
        <div>
          <div className="card" style={{ marginBottom: 14 }}>
            <h2>Background jobs</h2>
            <table><tbody>
              {jobs.data && Object.entries(jobs.data.jobs).map(([name, desc]) => (
                <tr key={name}><td><span style={{ fontFamily: 'var(--mono)' }}>{name}</span><div className="sub">{desc}</div></td>
                  <td className="num"><button className="btn" onClick={() => runJob(name)}>Run now</button></td></tr>
              ))}
            </tbody></table>
            <table style={{ marginTop: 10 }}>
              <thead><tr><th>Last runs</th><th>By</th><th>When</th><th>Result</th></tr></thead>
              <tbody>
                {jobs.data?.runs.slice(0, 5).map((r) => (
                  <tr key={r.id}><td style={{ fontFamily: 'var(--mono)' }}>{r.jobName}</td><td>{r.triggeredBy}</td><td style={{ whiteSpace: 'nowrap' }}>{ago(r.startedAt)}</td><td title={r.detail ?? ''}>{r.status}</td></tr>
                ))}
              </tbody>
            </table>
          </div>
          <div className="card" style={{ marginBottom: 14 }}>
            <h2>Connectors</h2>
            <table>
              <thead><tr><th>Connector</th><th>Direction</th><th>Where</th><th>On</th></tr></thead>
              <tbody>
                {connectors.data?.map((c) => (
                  <tr key={c.name}><td title={c.description}>{c.name}</td><td>{c.direction}</td><td className="sub" style={{ fontFamily: 'var(--mono)', fontSize: 11 }}>{c.endpoint}</td><td>{c.enabled ? 'Yes' : 'No'}</td></tr>
                ))}
              </tbody>
            </table>
          </div>
          <div className="card">
            <h2>Audit trail</h2>
            <div className="filters">
              <label className="grow">Search<input type="search" placeholder="Person, action or item" value={auditFind} onChange={(e) => setAuditFind(e.target.value)} /></label>
              <span className="count">{auditShown.length} of {audit.data?.length ?? 0} latest entries</span>
            </div>
            <div className="table-wrap" style={{ maxHeight: 320 }}>
            <table>
              <thead><tr><th>When</th><th>Who</th><th>Action</th><th>Item</th></tr></thead>
              <tbody>
                {auditShown.map((e) => (
                  <tr key={e.id}><td style={{ whiteSpace: 'nowrap' }}>{ago(e.ts)}</td><td>{e.actor}</td><td>{e.action}</td><td>{e.entityType} {e.entityId}</td></tr>
                ))}
              </tbody>
            </table>
            </div>
          </div>
        </div>
      </div>
      <h2>Devices</h2>
      <div className="card">
        <div className="filters">
          <label className="grow">Search<input type="search" placeholder="Device, asset, enabled or disabled" value={deviceFind} onChange={(e) => setDeviceFind(e.target.value)} /></label>
          <span className="count">{devicesShown.length} of {devices.data?.length ?? 0} devices</span>
        </div>
        <table>
          <thead><tr><th>Device</th><th>Asset</th><th>Status</th><th>Last seen</th><th /></tr></thead>
          <tbody>
            {devicesShown.map((d) => (
              <tr key={d.deviceId}>
                <td style={{ fontFamily: 'var(--mono)' }}>{d.deviceId}</td>
                <td style={{ fontFamily: 'var(--mono)' }}>{d.assetId}</td>
                <td>{d.enabled ? 'Enabled' : 'Disabled'}</td>
                <td>{ago(d.lastSeenAt)}</td>
                <td className="num">
                  <span style={{ display: 'inline-flex', gap: 8 }}>
                    <button className="btn" onClick={() => rotate(d.deviceId)}>Rotate key</button>
                    <button className="btn" disabled={!d.enabled} onClick={() => disable(d.deviceId)}>Disable</button>
                  </span>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </>
  );
}
