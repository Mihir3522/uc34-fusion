import { NavLink, Route, Routes } from 'react-router-dom';
import { api } from './api';
import { signOut } from './auth';
import { config } from './config';
import { usePoll } from './components/ui';
import Alerts from './pages/Alerts';
import AssetDetail from './pages/AssetDetail';
import Comparison from './pages/Comparison';
import Fleet from './pages/Fleet';
import Models from './pages/Models';

export default function App() {
  const me = usePoll(api.me, 60000);
  const open = usePoll(() => api.alerts({ status: 'OPEN' }), 3000);
  const roles = me.data?.roles ?? [];
  return (
    <div className="shell">
      <nav className="nav" aria-label="Main">
        <div className="brand">Equipment Intelligence</div>
        <div className="brand-sub">UC34 · Multisensor Fusion</div>
        <NavLink to="/" end>Fleet health</NavLink>
        <NavLink to="/alerts">Alerts {open.data && open.data.length > 0 && <span className="count">{open.data.length}</span>}</NavLink>
        <NavLink to="/comparison">Threshold vs fusion</NavLink>
        <NavLink to="/models">Models</NavLink>
        <div className="nav-foot">
          {me.data && <div>{me.data.username}<br />{roles.join(', ').toLowerCase().replaceAll('_', ' ')}</div>}
          {config.mock ? <div style={{ marginTop: 8 }}>Offline demo data</div> : <button className="btn" onClick={() => signOut()}>Sign out</button>}
        </div>
      </nav>
      <main>
        <Routes>
          <Route path="/" element={<Fleet />} />
          <Route path="/alerts" element={<Alerts roles={roles} />} />
          <Route path="/assets/:id" element={<AssetDetail roles={roles} />} />
          <Route path="/comparison" element={<Comparison />} />
          <Route path="/models" element={<Models roles={roles} />} />
        </Routes>
      </main>
    </div>
  );
}
