import { useState } from 'react';
import { api } from '../api';
import { t } from '../i18n';
import { matches, usePoll } from '../components/ui';
import type { CustomRole, UserView } from '../types';

const ROLES = ['OPERATOR', 'RELIABILITY_ENGINEER', 'PLANT_MANAGER', 'ADMIN'];
const short: Record<string, string> = { OPERATOR: 'Operator', RELIABILITY_ENGINEER: 'Engineer', PLANT_MANAGER: 'Manager', ADMIN: 'Admin' };
const EMPTY_ROLE = { name: '', title: '', description: '', permissions: [] as string[] };
const flip = (list: string[], x: string) => (list.includes(x) ? list.filter((y) => y !== x) : [...list, x]);

/** User management (ADMIN): users, built-in roles, custom roles and their permissions, and the role matrix. */
export default function Users({ me }: { me: string }) {
  const users = usePoll(api.users, 15000);
  const matrix = usePoll(api.roleMatrix, 600000);
  const custom = usePoll(api.customRoles, 30000);
  const [msg, setMsg] = useState<string | null>(null);
  const [form, setForm] = useState({ username: '', firstName: '', lastName: '', email: '', roles: ['OPERATOR'] as string[] });
  const [f, setF] = useState({ q: '', role: '', status: '' });
  const [role, setRole] = useState(EMPTY_ROLE);
  const [editing, setEditing] = useState<string | null>(null);

  const customRoles = custom.data?.roles ?? [];
  const label = (code: string) => custom.data?.permissions.find((p) => p.code === code)?.label ?? code;
  const customOf = (username: string) => customRoles.filter((r) => r.users.includes(username.toLowerCase())).map((r) => r.name);

  const run = async (fn: () => Promise<string>) => {
    try {
      setMsg(await fn());
    } catch (e) {
      setMsg(`Not done: ${(e as Error).message}`);
    }
    users.reload();
    custom.reload();
  };
  const toggleRole = (u: UserView, r: string) => {
    const roles = flip(u.roles, r);
    if (!roles.length) return setMsg('A user needs at least one built-in role.');
    return run(async () => { await api.setUserRoles(u.id, roles); return `Roles of ${u.username} updated. They are signed out and must sign in again.`; });
  };
  const toggleCustom = (u: UserView, name: string) => run(async () => {
    await api.assignCustomRoles(u.username, flip(customOf(u.username), name));
    return `Custom roles of ${u.username} updated. The change applies within 10 seconds.`;
  });
  const create = () => run(async () => {
    const r = await api.createUser(form);
    setForm({ username: '', firstName: '', lastName: '', email: '', roles: ['OPERATOR'] });
    return `User ${r.user.username} created. Temporary password (shown once): ${r.temporaryPassword}. They must change it at first sign-in.`;
  });
  const saveRole = () => run(async () => {
    await api.saveCustomRole(role, editing === null);
    const done = `Role ${role.name} ${editing === null ? 'created' : 'updated'}.`;
    setRole(EMPTY_ROLE);
    setEditing(null);
    return done;
  });
  const editRole = (r: CustomRole) => {
    setEditing(r.name);
    setRole({ name: r.name, title: r.title, description: r.description, permissions: r.permissions });
  };
  const removeRole = (r: CustomRole) => window.confirm(`Delete the role ${r.title}? ${r.users.length} user(s) will lose its permissions.`)
    && run(async () => { await api.deleteCustomRole(r.name); return `Role ${r.name} deleted.`; });

  const shown = (users.data ?? []).filter((u) => matches(f.q, u.username, u.firstName, u.lastName, u.email)
    && (!f.role || u.roles.includes(f.role) || customOf(u.username).includes(f.role))
    && (!f.status || (f.status === 'active') === u.enabled));
  const nameOk = /^[A-Z][A-Z0-9_]{2,31}$/.test(role.name);

  return (
    <>
      <div className="page-head">
        <div>
          <h1>{t('nav.users')}</h1>
          <div className="sub">Accounts are held by the identity provider; every change here is audited</div>
        </div>
      </div>
      {msg && <div className="card notice" role="status">{msg}</div>}
      {users.error && <div className="card notice error" role="alert">Could not load users: {users.error}</div>}
      <div className="filters">
        <label className="grow">Search<input type="search" placeholder="Username, name or email" value={f.q} onChange={(e) => setF({ ...f, q: e.target.value })} /></label>
        <label>Role
          <select value={f.role} onChange={(e) => setF({ ...f, role: e.target.value })}>
            <option value="">Any role</option>
            {ROLES.map((r) => <option key={r} value={r}>{short[r]}</option>)}
            {customRoles.map((r) => <option key={r.name} value={r.name}>{r.title}</option>)}
          </select>
        </label>
        <label>Status
          <select value={f.status} onChange={(e) => setF({ ...f, status: e.target.value })}>
            <option value="">Any</option><option value="active">Active</option><option value="disabled">Disabled</option>
          </select>
        </label>
        {users.data && <span className="count">{shown.length} of {users.data.length} users</span>}
      </div>
      <div className="card" style={{ marginBottom: 18, overflowX: 'auto' }}>
        <table>
          <thead><tr><th>User</th><th>Name</th><th>Email</th>{ROLES.map((r) => <th key={r} style={{ textAlign: 'center' }}>{short[r]}</th>)}<th>Custom roles</th><th>Status</th><th /></tr></thead>
          <tbody>
            {shown.map((u) => {
              const self = u.username.toLowerCase() === me.toLowerCase();
              const held = customOf(u.username);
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
                  <td>
                    {customRoles.map((r) => (
                      <label key={r.name} className={`chip ${held.includes(r.name) ? '' : 'plain'}`} style={{ cursor: 'pointer' }}>
                        <input type="checkbox" checked={held.includes(r.name)} onChange={() => toggleCustom(u, r.name)} style={{ marginRight: 4 }} />{r.title}
                      </label>
                    ))}
                    {!customRoles.length && <span className="sub">—</span>}
                  </td>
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
        {users.data && !shown.length && <div className="empty">No user matches these filters.</div>}
      </div>
      <div className="grid two">
        <div className="card">
          <h2>Add a user</h2>
          <div className="grid" style={{ gridTemplateColumns: '1fr 1fr', gap: 10 }}>
            <label>Username<input className="input" value={form.username} placeholder="lower-case, e.g. r.patel" onChange={(e) => setForm({ ...form, username: e.target.value.toLowerCase().replace(/[^a-z0-9._-]/g, '') })} /></label>
            <label>Email<input className="input" type="email" value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} /></label>
            <label>First name<input className="input" value={form.firstName} onChange={(e) => setForm({ ...form, firstName: e.target.value })} /></label>
            <label>Last name<input className="input" value={form.lastName} onChange={(e) => setForm({ ...form, lastName: e.target.value })} /></label>
          </div>
          <fieldset style={{ border: 0, padding: 0, margin: '12px 0' }}>
            <legend className="sub">Built-in roles</legend>
            {ROLES.map((r) => (
              <label key={r} style={{ marginRight: 14 }}>
                <input type="checkbox" checked={form.roles.includes(r)} onChange={() => setForm({ ...form, roles: flip(form.roles, r) })} /> {short[r]}
              </label>
            ))}
          </fieldset>
          <button className="btn primary" disabled={!form.username || !form.email || !form.roles.length} onClick={create}>Create user</button>
          <div className="sub" style={{ marginTop: 8 }}>A temporary password is generated and shown once. Custom roles can be ticked in the table afterwards.</div>
        </div>
        <div className="card">
          <h2>{editing ? `Edit role ${editing}` : 'Create a role'}</h2>
          <div className="grid" style={{ gridTemplateColumns: '1fr 1fr', gap: 10 }}>
            <label>Role name
              <input className="input" placeholder="SHIFT_SUPERVISOR" disabled={editing !== null} value={role.name}
                onChange={(e) => setRole({ ...role, name: e.target.value.toUpperCase().replace(/[^A-Z0-9_]/g, '_') })} />
            </label>
            <label>Title<input className="input" placeholder="Shift supervisor" value={role.title} onChange={(e) => setRole({ ...role, title: e.target.value })} /></label>
          </div>
          <label style={{ display: 'block', marginTop: 10 }}>Description<input className="input" maxLength={255} value={role.description} onChange={(e) => setRole({ ...role, description: e.target.value })} /></label>
          <fieldset style={{ border: 0, padding: 0, margin: '12px 0' }}>
            <legend className="sub">Permissions this role adds</legend>
            {custom.data?.permissions.map((p) => (
              <label key={p.code} style={{ display: 'block', margin: '4px 0' }}>
                <input type="checkbox" checked={role.permissions.includes(p.code)} onChange={() => setRole({ ...role, permissions: flip(role.permissions, p.code) })} /> {p.label}
              </label>
            ))}
          </fieldset>
          <span style={{ display: 'inline-flex', gap: 8 }}>
            <button className="btn primary" disabled={!nameOk || role.title.trim().length < 3 || !role.permissions.length} onClick={saveRole}>{editing ? 'Save role' : 'Create role'}</button>
            {editing && <button className="btn" onClick={() => { setEditing(null); setRole(EMPTY_ROLE); }}>Cancel</button>}
          </span>
          <div className="sub" style={{ marginTop: 8 }}>
            A custom role adds permissions on top of a user&apos;s built-in role. User management, settings, devices and model training stay with the built-in roles.
          </div>
        </div>
      </div>
      <div className="card" style={{ marginBottom: 14 }}>
        <h2>Custom roles</h2>
        {custom.error && <div className="error">{custom.error}</div>}
        <table>
          <thead><tr><th>Role</th><th>Description</th><th>Permissions</th><th>Held by</th><th /></tr></thead>
          <tbody>
            {customRoles.map((r) => (
              <tr key={r.name}>
                <td style={{ verticalAlign: 'top' }}>{r.title}<div className="sub" style={{ fontFamily: 'var(--mono)', fontSize: 11 }}>{r.name}</div></td>
                <td style={{ verticalAlign: 'top' }}>{r.description || '—'}</td>
                <td style={{ verticalAlign: 'top' }}>{r.permissions.map((p) => <span key={p} className="chip">{label(p)}</span>)}</td>
                <td style={{ verticalAlign: 'top' }}>{r.users.length ? r.users.join(', ') : <span className="sub">Nobody yet</span>}</td>
                <td className="num" style={{ verticalAlign: 'top' }}>
                  <span style={{ display: 'inline-flex', gap: 8 }}>
                    <button className="btn" onClick={() => editRole(r)}>Edit</button>
                    <button className="btn danger" onClick={() => removeRole(r)}>Delete</button>
                  </span>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
        {custom.data && !customRoles.length && <div className="empty">No custom roles yet. Create one above, then tick it for a user in the table.</div>}
      </div>
      <div className="card">
        <h2>Built-in roles and responsibilities</h2>
        <table>
          <thead><tr><th>Role</th><th>Responsible for</th><th>Allowed to</th></tr></thead>
          <tbody>
            {matrix.data?.map((r) => (
              <tr key={r.role}><td style={{ verticalAlign: 'top' }}>{r.title}</td><td style={{ verticalAlign: 'top' }}>{r.responsibilities.join('; ')}</td><td style={{ verticalAlign: 'top' }}>{r.permissions.join('; ')}</td></tr>
            ))}
          </tbody>
        </table>
      </div>
    </>
  );
}
