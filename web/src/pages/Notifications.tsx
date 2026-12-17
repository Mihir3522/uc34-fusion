import { Link } from 'react-router-dom';
import { api } from '../api';
import { t } from '../i18n';
import { SeverityPill, ago, usePoll } from '../components/ui';

/** Notification Service: one in-app notification per opened alert. */
export default function Notifications() {
  const { data, error } = usePoll(api.notifications, 5000);
  return (
    <>
      <div className="page-head">
        <div>
          <h1>{t('nav.notifications')}</h1>
          <div className="sub">{t('notifications.sub')}</div>
        </div>
      </div>
      {error && <div className="error">{error}</div>}
      <div className="card">
        <table>
          <thead><tr><th>When</th><th>Severity</th><th>Asset</th><th>Message</th><th>Webhook</th></tr></thead>
          <tbody>
            {data?.map((n) => (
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
        {data && !data.length && <div className="empty">No notifications yet.</div>}
      </div>
    </>
  );
}
