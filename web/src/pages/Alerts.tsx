import { useState } from 'react';
import { api } from '../api';
import { t } from '../i18n';
import { usePoll } from '../components/ui';
import AlertCard from './AlertCard';

const FILTERS = [['', 'All'], ['OPEN', 'Open'], ['ACKNOWLEDGED', 'Acknowledged'], ['RESOLVED', 'Resolved']] as const;

export default function Alerts({ roles }: { roles: string[] }) {
  const [status, setStatus] = useState('');
  const { data, error, reload } = usePoll(() => api.alerts({ status: status || undefined }), 3000, [status]);
  return (
    <>
      <div className="page-head">
        <div>
          <h1>{t('alerts.title')}</h1>
          <div className="sub">{t('alerts.sub')}</div>
        </div>
        <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap' }}>
          <div className="seg" role="group" aria-label="Filter by status">
            {FILTERS.map(([v, l]) => <button key={v} className={status === v ? 'on' : ''} onClick={() => setStatus(v)}>{l}</button>)}
          </div>
          <button className="btn" onClick={() => api.download('alerts')}>{t('btn.export')}</button>
        </div>
      </div>
      {error && <div className="error">{error}</div>}
      {data?.map((a) => <AlertCard key={a.id} a={a} roles={roles} onChange={reload} />)}
      {data && !data.length && <div className="card empty">No alerts — the fleet is operating normally.</div>}
    </>
  );
}
