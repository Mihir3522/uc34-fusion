import { t } from '../i18n';

const TOPICS: { title: string; roles: string[]; steps: string[] }[] = [
  { title: 'Find the asset that needs attention', roles: ['OPERATOR', 'PLANT_MANAGER', 'RELIABILITY_ENGINEER', 'ADMIN'],
    steps: ['Open Fleet health. Each tile is one asset with a health index from 0 to 100.', '● Good is 80 or more, ▲ Watch is 50 to 80, ◆ Critical is below 50, ○ Stale means no data for 30 seconds.', 'Select a tile to see its trend, what is driving the score, and its alerts.'] },
  { title: 'Read and acknowledge an alert', roles: ['OPERATOR', 'RELIABILITY_ENGINEER', 'ADMIN'],
    steps: ['Open Alerts. One alert covers one fault episode; repeats are grouped into it.', 'The coloured bar shows which sensors drive the alert and by how much.', 'Select Acknowledge to show the alert is being handled. Add a note if useful.'] },
  { title: 'Resolve an alert', roles: ['RELIABILITY_ENGINEER', 'ADMIN'],
    steps: ['After the cause is fixed, select Resolve and enter what was done.', 'If the asset relapses within 10 minutes, the same alert re-opens.'] },
  { title: 'Attach a report or photo', roles: ['OPERATOR', 'RELIABILITY_ENGINEER', 'ADMIN'],
    steps: ['Open the asset and scroll to Documents.', 'Choose a pdf, png, jpg, txt or csv file up to 10 MB.'] },
  { title: 'Compare thresholds with fusion', roles: ['PLANT_MANAGER', 'RELIABILITY_ENGINEER', 'ADMIN'],
    steps: ['Open Threshold vs fusion for false alarms per asset per day, F1 and detection delay.', 'Select Export CSV to download the figures.'] },
  { title: 'Retrain and activate a model', roles: ['RELIABILITY_ENGINEER', 'ADMIN'],
    steps: ['On Models select Retrain from history and wait for the new version.', 'Select Request activation. A different engineer or administrator must approve it.'] },
  { title: 'Change settings and run jobs', roles: ['ADMIN'],
    steps: ['Open Administration. Edit a value and select Save; it applies within 30 seconds.', 'Feature flags switch notifications, exports and integration events on or off.', 'Run now starts a background job immediately; every run is listed.'] },
];

/** Help & User Guidance: task-based help, filtered to what the signed-in user's roles can do. */
export default function Help({ roles }: { roles: string[] }) {
  const mine = TOPICS.filter((x) => !roles.length || x.roles.some((r) => roles.includes(r)));
  return (
    <>
      <div className="page-head">
        <div>
          <h1>{t('nav.help')}</h1>
          <div className="sub">How to do the tasks your role allows</div>
        </div>
      </div>
      <div className="grid two">
        {mine.map((x) => (
          <div className="card" key={x.title}>
            <h2>{x.title}</h2>
            <ol style={{ margin: 0, paddingLeft: 20 }}>{x.steps.map((s) => <li key={s} style={{ marginBottom: 6 }}>{s}</li>)}</ol>
          </div>
        ))}
      </div>
      <div className="card sub">Terms: <b>health index</b> is one 0–100 score per asset; <b>mode</b> is idle, load or transit; an <b>anomaly score</b> above 1.0 means the asset is outside its learned normal behaviour for that mode.</div>
    </>
  );
}
