import { useEffect, useState } from 'react';
import { NavLink, Route, Routes } from 'react-router-dom';
import { api } from './api';
import { signOut } from './auth';
import { config } from './config';
import Logo from './components/Logo';
import { usePoll } from './components/ui';
import { applyTheme, currentTheme } from './theme';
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
import Reports from './pages/Reports';
import Users from './pages/Users';

export default function App() {
  const me = usePoll(api.me, 60000);
  const open = usePoll(() => api.alerts({ status: 'OPEN' }), 3000);
  const roles = me.data?.roles ?? [];
  // Pages check built-in roles by name and permissions as P_<code>, so custom roles work everywhere.
  const grants = [...roles, ...(me.data?.permissions ?? []).map((p) => `P_${p}`)];
  const customRoles = me.data?.customRoles ?? [];
  const [theme, setTheme] = useState(currentTheme());
  const switchTheme = () => {
    const next = theme === 'dark' ? 'light' : 'dark';
    applyTheme(next, true);
    setTheme(next);
  };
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
        <div className="brand-row">
          <Logo />
          <div>
            <div className="brand">Equipment Intelligence</div>
            <div className="brand-sub">UC34 · Multisensor Fusion</div>
          </div>
        </div>
        <div className="nav-group">Monitor</div>
        <NavLink to="/" end>{t('nav.fleet')}</NavLink>
        <NavLink to="/alerts">{t('nav.alerts')} {open.data && open.data.length > 0 && <span className="count">{open.data.length}</span>}</NavLink>
        <NavLink to="/notifications">{t('nav.notifications')}</NavLink>
        <div className="nav-group">Analyse</div>
        <NavLink to="/comparison">{t('nav.comparison')}</NavLink>
        <NavLink to="/reports">{t('nav.reports')}</NavLink>
        <NavLink to="/models">{t('nav.models')}</NavLink>
        {isAdmin && <div className="nav-group">Manage</div>}
        {isAdmin && <NavLink to="/users">{t('nav.users')}</NavLink>}
        {isAdmin && <NavLink to="/admin">{t('nav.admin')}</NavLink>}
        <div className="nav-group">Support</div>
        <NavLink to="/help">{t('nav.help')}</NavLink>
        <div className="nav-foot">
          {me.data && (
            <NavLink to="/profile" className="who">
              <span>
                {me.data.username}
                <small>{[...roles.map((r) => r.toLowerCase().replaceAll('_', ' ')), ...customRoles.map((r) => r.toLowerCase().replaceAll('_', ' '))].join(', ')}</small>
              </span>
            </NavLink>
          )}
          <div className="row">
            <select aria-label={t('nav.language')} value={lang} onChange={(e) => setLang(e.target.value as Lang)}>
              {LANGS.map((l) => <option key={l.code} value={l.code}>{l.label}</option>)}
            </select>
            <button className="btn" onClick={switchTheme} aria-label={`Switch to ${theme === 'dark' ? 'light' : 'dark'} theme`} title={`Switch to ${theme === 'dark' ? 'light' : 'dark'} theme`}>
              {theme === 'dark' ? '☀ Light' : '☾ Dark'}
            </button>
          </div>
          {config.mock ? <div style={{ marginTop: 8 }}>Offline demo data</div> : <button className="btn" style={{ width: '100%' }} onClick={out}>{t('nav.signout')}</button>}
        </div>
      </nav>
      <main>
        <Routes>
          <Route path="/" element={<Fleet />} />
          <Route path="/alerts" element={<Alerts roles={grants} />} />
          <Route path="/notifications" element={<Notifications />} />
          <Route path="/assets/:id" element={<AssetDetail roles={grants} />} />
          <Route path="/reports" element={<Reports />} />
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
