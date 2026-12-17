import { useRef, useState } from 'react';
import { api } from '../api';
import { ago, usePoll } from '../components/ui';

/** File & Document Management: inspection reports and photos attached to an asset or alert. */
export default function Documents({ entityType, entityId, roles }: { entityType: 'asset' | 'alert'; entityId: string; roles: string[] }) {
  const docs = usePoll(() => api.documents(entityType, entityId), 15000, [entityType, entityId]);
  const [msg, setMsg] = useState<string | null>(null);
  const input = useRef<HTMLInputElement>(null);
  const canUpload = roles.some((r) => ['OPERATOR', 'RELIABILITY_ENGINEER', 'ADMIN'].includes(r));
  const upload = async (file: File | undefined) => {
    if (!file) return;
    try {
      await api.uploadDocument(entityType, entityId, file);
      setMsg(`${file.name} uploaded.`);
    } catch (e) {
      setMsg(`Not uploaded: ${(e as Error).message}`);
    }
    if (input.current) input.current.value = '';
    docs.reload();
  };
  return (
    <>
      <h2>Documents</h2>
      <div className="card" style={{ marginBottom: 18 }}>
        <table>
          <thead><tr><th>File</th><th>Uploaded by</th><th>When</th><th className="num">Size</th><th /></tr></thead>
          <tbody>
            {docs.data?.map((d) => (
              <tr key={d.id}>
                <td>{d.filename}</td><td>{d.uploadedBy}</td><td>{ago(d.uploadedAt)}</td>
                <td className="num">{(d.sizeBytes / 1024).toFixed(0)} KB</td>
                <td className="num"><button className="btn" onClick={() => api.openDocument(d)}>Download</button></td>
              </tr>
            ))}
          </tbody>
        </table>
        {docs.data && !docs.data.length && <div className="sub" style={{ padding: '8px 10px' }}>No documents attached.</div>}
        <div style={{ display: 'flex', gap: 12, alignItems: 'center', marginTop: 12, flexWrap: 'wrap' }}>
          <label className="sub">Attach a report or photo (pdf, png, jpg, txt, csv · up to 10 MB){' '}
            <input ref={input} type="file" disabled={!canUpload} accept=".pdf,.png,.jpg,.jpeg,.txt,.csv" onChange={(e) => upload(e.target.files?.[0])} />
          </label>
          {msg && <span className="sub" role="status">{msg}</span>}
        </div>
      </div>
    </>
  );
}
