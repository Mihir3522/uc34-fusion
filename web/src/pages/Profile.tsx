import { api } from '../api';
import { accountUrl, signOut } from '../auth';
import { config } from '../config';
import { LANGS, lang, setLang, t, type Lang } from '../i18n';
import type { Me } from '../types';

/** My profile: who is signed in, their roles and responsibilities, preferences, and sign-out. */
export default function Profile({ me }: { me: Me | null }) {
  if (!me) return <div className="empty">Loading profile…</div>;
  const name = [me.firstName, me.lastName].filter(Boolean).join(' ') || me.username;
  const out = async () => {
    await api.sessionEvent('logout').catch(() => undefined);
    if (!config.mock) await signOut();
  };
  return (
    <>
      <div className="page-head">
        <div>
          <h1>{t('nav.profile')}</h1>
          <div className="sub">Your account, what your roles allow, and your preferences</div>
        </div>
        <button className="btn" onClick={out}>{t('nav.signout')}</button>
      </div>
      <div className="grid two">
        <div className="card">
          <h2>Account</h2>
          <table><tbody>
            <tr><td>Name</td><td className="num">{name}</td></tr>
            <tr><td>Username</td><td className="num" style={{ fontFamily: 'var(--mono)' }}>{me.username}</td></tr>
            <tr><td>Email</td><td className="num">{me.email || '—'}</td></tr>
            <tr><td>Session valid until</td><td className="num">{me.sessionExpiresAt ? new Date(me.sessionExpiresAt).toLocaleTimeString() : '—'} <span className="sub">(renews while you work)</span></td></tr>
          </tbody></table>
          <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap', marginTop: 14 }}>
            <a className="btn" href={accountUrl()} target="_blank" rel="noreferrer">Change password and security settings</a>
          </div>
          <div className="sub" style={{ marginTop: 8 }}>Your password and sign-in history are kept by the identity provider (Keycloak), not by this application.</div>
        </div>
        <div className="card">
          <h2>Preferences</h2>
          <label>{t('nav.language')}
            <select value={lang} onChange={(e) => setLang(e.target.value as Lang)} style={{ display: 'block', margin: '4px 0', padding: 6, background: 'var(--surface-2)', color: 'var(--text-primary)', border: '1px solid var(--border)', borderRadius: 6 }}>
              {LANGS.map((l) => <option key={l.code} value={l.code}>{l.label}</option>)}
            </select>
          </label>
          <div className="sub">Saved in this browser.</div>
        </div>
      </div>
      <h2>Your roles and responsibilities</h2>
      <div className="grid two">
        {(me.roleDetails ?? []).map((r) => (
          <div className="card" key={r.role}>
            <h2>{r.title}</h2>
            <div className="sub">Responsible for</div>
            <ul style={{ margin: '4px 0 12px', paddingLeft: 20 }}>{r.responsibilities.map((x) => <li key={x}>{x}</li>)}</ul>
            <div className="sub">Allowed to</div>
            <ul style={{ margin: '4px 0 0', paddingLeft: 20 }}>{r.permissions.map((x) => <li key={x}>{x}</li>)}</ul>
          </div>
        ))}
      </div>
    </>
  );
}
