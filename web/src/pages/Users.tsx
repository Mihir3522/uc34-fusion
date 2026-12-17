import { useState } from 'react';
import { api } from '../api';
import { t } from '../i18n';
import { usePoll } from '../components/ui';
import type { UserView } from '../types';

const ROLES = ['OPERATOR', 'RELIABILITY_ENGINEER', 'PLANT_MANAGER', 'ADMIN'];
const short: Record<string, string> = { OPERATOR: 'Operator', RELIABILITY_ENGINEER: 'Engineer', PLANT_MANAGER: 'Manager', ADMIN: 'Admin' };
const field = { padding: 6, background: 'var(--surface-2)', color: 'var(--text-primary)', border: '1px solid var(--border)', borderRadius: 6, width: '100%' } as const;

/** User management (ADMIN): create users, assign roles, disable, reset password; plus the role matrix. */
export default function Users({ me }: { me: string }) {
  const users = usePoll(api.users, 15000);
  const matrix = usePoll(api.roleMatrix, 600000);
  const [msg, setMsg] = useState<string | null>(null);
  const [form, setForm] = useState({ username: '', firstName: '', lastName: '', email: '', roles: ['OPERATOR'] as string[] });
  const run = async (fn: () => Promise<string>) => {
    try {
      setMsg(await fn());
    } catch (e) {
      setMsg(`Not done: ${(e as Error).message}`);
    }
    users.reload();
  };
  const toggleRole = (u: UserView, role: string) => {
    const roles = u.roles.includes(role) ? u.roles.filter((r) => r !== role) : [...u.roles, role];
    if (!roles.length) return setMsg('A user needs at least one role.');
    return run(async () => { await api.setUserRoles(u.id, roles); return `Roles of ${u.username} updated. They are signed out and must sign in again.`; });
  };
  const create = () => run(async () => {
    const r = await api.createUser(form);
    setForm({ username: '', firstName: '', lastName: '', email: '', roles: ['OPERATOR'] });
    return `User ${r.user.username} created. Temporary password (shown once): ${r.temporaryPassword}. They must change it at first sign-in.`;
  });
  return (
    <>
      <div className="page-head">
        <div>
          <h1>{t('nav.users')}</h1>
          <div className="sub">Accounts are held by the identity provider; every change here is audited</div>
        </div>
      </div>
      {msg && <div className="card" role="status" style={{ marginBottom: 12, wordBreak: 'break-word' }}>{msg}</div>}
      {users.error && <div className="error">{users.error}</div>}
      <div className="card" style={{ marginBottom: 18, overflowX: 'auto' }}>
        <table>
          <thead><tr><th>User</th><th>Name</th><th>Email</th>{ROLES.map((r) => <th key={r} style={{ textAlign: 'center' }}>{short[r]}</th>)}<th>Status</th><th /></tr></thead>
          <tbody>
            {users.data?.map((u) => {
              const self = u.username.toLowerCase() === me.toLowerCase();
              return (
                <tr key={u.id}>
                  <td style={{ fontFamily: 'var(--mono)' }}>{u.username}{self && <span className="sub"> (you)</span>}</td>
                  <td>{u.firstName} {u.lastName}</td>
                  <td>{u.email}</td>
                  {ROLES.map((r) => (
                    <td key={r} style={{ textAlign: 'center' }}>
                      <input type="checkbox" aria-label={`${u.username}: ${short[r]}`} checked={u.roles.includes(r)} disabled={self && r === 'ADMIN'} onChange={() => toggleRole(u, r)} />
                    </td>
                  ))}
                  <td>{u.enabled ? 'Active' : 'Disabled'}</td>
                  <td className="num">
                    <span style={{ display: 'inline-flex', gap: 8 }}>
                      <button className="btn" onClick={() => window.confirm(`Reset the password of ${u.username}?`) && run(async () => { const r = await api.resetUserPassword(u.id); return `Temporary password for ${u.username} (shown once): ${r.temporaryPassword}`; })}>Reset password</button>
                      <button className="btn" disabled={self} onClick={() => run(async () => { await api.setUserEnabled(u.id, !u.enabled); return `${u.username} ${u.enabled ? 'disabled and signed out' : 'enabled'}.`; })}>{u.enabled ? 'Disable' : 'Enable'}</button>
                    </span>
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
      <div className="grid two">
        <div className="card">
          <h2>Add a user</h2>
          <div className="grid" style={{ gridTemplateColumns: '1fr 1fr', gap: 10 }}>
            <label>Username<input style={field} value={form.username} onChange={(e) => setForm({ ...form, username: e.target.value })} /></label>
            <label>Email<input style={field} type="email" value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} /></label>
            <label>First name<input style={field} value={form.firstName} onChange={(e) => setForm({ ...form, firstName: e.target.value })} /></label>
            <label>Last name<input style={field} value={form.lastName} onChange={(e) => setForm({ ...form, lastName: e.target.value })} /></label>
          </div>
          <fieldset style={{ border: 0, padding: 0, margin: '12px 0' }}>
            <legend className="sub">Roles</legend>
            {ROLES.map((r) => (
              <label key={r} style={{ marginRight: 14 }}>
                <input type="checkbox" checked={form.roles.includes(r)} onChange={() => setForm({ ...form, roles: form.roles.includes(r) ? form.roles.filter((x) => x !== r) : [...form.roles, r] })} /> {short[r]}
              </label>
            ))}
          </fieldset>
          <button className="btn primary" disabled={!form.username || !form.email || !form.roles.length} onClick={create}>Create user</button>
          <div className="sub" style={{ marginTop: 8 }}>A temporary password is generated and shown once.</div>
        </div>
        <div className="card">
          <h2>Roles and responsibilities</h2>
          <table>
            <thead><tr><th>Role</th><th>Responsible for</th><th>Allowed to</th></tr></thead>
            <tbody>
              {matrix.data?.map((r) => (
                <tr key={r.role}><td style={{ verticalAlign: 'top' }}>{r.title}</td><td style={{ verticalAlign: 'top' }}>{r.responsibilities.join('; ')}</td><td style={{ verticalAlign: 'top' }}>{r.permissions.join('; ')}</td></tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </>
  );
}
