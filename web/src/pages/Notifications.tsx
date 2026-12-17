import { useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api';
import { t } from '../i18n';
import { SeverityPill, ago, matches, usePoll } from '../components/ui';

/** Notification Service: one in-app notification per opened alert. */
export default function Notifications() {
  const { data, error } = usePoll(api.notifications, 5000);
  const [f, setF] = useState({ q: '', severity: '' });
  const shown = (data ?? []).filter((n) => (!f.severity || n.severity === f.severity) && matches(f.q, n.assetId, n.message));
  return (
    <>
      <div className="page-head">
        <div>
          <h1>{t('nav.notifications')}</h1>
          <div className="sub">{t('notifications.sub')}</div>
        </div>
      </div>
      <div className="filters">
        <label className="grow">Search<input type="search" placeholder="Asset or message" value={f.q} onChange={(e) => setF({ ...f, q: e.target.value })} /></label>
        <label>Severity
          <select value={f.severity} onChange={(e) => setF({ ...f, severity: e.target.value })}>
            <option value="">Any</option><option value="CRITICAL">Critical</option><option value="MAJOR">Major</option><option value="MINOR">Minor</option>
          </select>
        </label>
        {data && <span className="count">{shown.length} of {data.length} notifications</span>}
      </div>
      {error && <div className="error">{error}</div>}
      <div className="card">
        <table>
          <thead><tr><th>When</th><th>Severity</th><th>Asset</th><th>Message</th><th>Webhook</th></tr></thead>
          <tbody>
            {shown.map((n) => (
              <tr key={n.id}>
                <td style={{ whiteSpace: 'nowrap' }}>{ago(n.ts)}</td>
                <td><SeverityPill severity={n.severity} /></td>
                <td><Link to={`/assets/${n.assetId}`} style={{ fontFamily: 'var(--mono)' }}>{n.assetId}</Link></td>
                <td>{n.message}</td>
                <td className="sub">{n.webhookStatus === 'SENT' ? 'Sent' : 'Not configured'}</td>
              </tr>
            ))}
          </tbody>
        </table>
        {data && !shown.length && <div className="empty">{data.length ? 'No notification matches these filters.' : 'No notifications yet.'}</div>}
      </div>
    </>
  );
}
