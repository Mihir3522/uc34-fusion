import { useEffect } from 'react';
import { NavLink, Route, Routes } from 'react-router-dom';
import { api } from './api';
import { signOut } from './auth';
import { config } from './config';
import { usePoll } from './components/ui';
import { LANGS, lang, setLang, t, type Lang } from './i18n';
import Admin from './pages/Admin';
import Alerts from './pages/Alerts';
import AssetDetail from './pages/AssetDetail';
import Comparison from './pages/Comparison';
import Fleet from './pages/Fleet';
import Help from './pages/Help';
import Models from './pages/Models';
import Notifications from './pages/Notifications';
import Profile from './pages/Profile';
import Users from './pages/Users';

export default function App() {
  const me = usePoll(api.me, 60000);
  const open = usePoll(() => api.alerts({ status: 'OPEN' }), 3000);
  const roles = me.data?.roles ?? [];
  const isAdmin = roles.includes('ADMIN');
  const username = me.data?.username;
  // One sign-in entry in the audit trail per browser session.
  useEffect(() => {
    if (!username) return;
    try {
      if (window.sessionStorage.getItem('uc34.session-recorded')) return;
      window.sessionStorage.setItem('uc34.session-recorded', '1');
    } catch {
      /* storage unavailable: record anyway */
    }
    api.sessionEvent('login').catch(() => undefined);
  }, [username]);
  const out = async () => {
    await api.sessionEvent('logout').catch(() => undefined);
    await signOut();
  };
  return (
    <div className="shell">
      <nav className="nav" aria-label="Main">
        <div className="brand">Equipment Intelligence</div>
        <div className="brand-sub">UC34 · Multisensor Fusion</div>
        <NavLink to="/" end>{t('nav.fleet')}</NavLink>
        <NavLink to="/alerts">{t('nav.alerts')} {open.data && open.data.length > 0 && <span className="count">{open.data.length}</span>}</NavLink>
        <NavLink to="/notifications">{t('nav.notifications')}</NavLink>
        <NavLink to="/comparison">{t('nav.comparison')}</NavLink>
        <NavLink to="/models">{t('nav.models')}</NavLink>
        {isAdmin && <NavLink to="/users">{t('nav.users')}</NavLink>}
        {isAdmin && <NavLink to="/admin">{t('nav.admin')}</NavLink>}
        <NavLink to="/help">{t('nav.help')}</NavLink>
        <div className="nav-foot">
          <label>
            {t('nav.language')}
            <select value={lang} onChange={(e) => setLang(e.target.value as Lang)} style={{ display: 'block', width: '100%', margin: '4px 0 12px', padding: 6, background: 'var(--surface-2)', color: 'var(--text-primary)', border: '1px solid var(--border)', borderRadius: 6 }}>
              {LANGS.map((l) => <option key={l.code} value={l.code}>{l.label}</option>)}
            </select>
          </label>
          {me.data && <NavLink to="/profile" style={{ display: 'block', padding: '6px 0' }}>{me.data.username}<br />{roles.join(', ').toLowerCase().replaceAll('_', ' ')}</NavLink>}
          {config.mock ? <div style={{ marginTop: 8 }}>Offline demo data</div> : <button className="btn" onClick={out}>{t('nav.signout')}</button>}
        </div>
      </nav>
      <main>
        <Routes>
          <Route path="/" element={<Fleet />} />
          <Route path="/alerts" element={<Alerts roles={roles} />} />
          <Route path="/notifications" element={<Notifications />} />
          <Route path="/assets/:id" element={<AssetDetail roles={roles} />} />
          <Route path="/comparison" element={<Comparison />} />
          <Route path="/models" element={<Models roles={roles} username={me.data?.username ?? ''} />} />
          {isAdmin && <Route path="/admin" element={<Admin />} />}
          {isAdmin && <Route path="/users" element={<Users me={me.data?.username ?? ''} />} />}
          <Route path="/profile" element={<Profile me={me.data} />} />
          <Route path="/help" element={<Help roles={roles} />} />
        </Routes>
      </main>
    </div>
  );
}
