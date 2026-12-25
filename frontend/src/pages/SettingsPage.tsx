import { useState, type FormEvent } from 'react';
import { useQuery } from '@tanstack/react-query';
import { useNavigate } from 'react-router-dom';
import { ApiError } from '../api/client';
import { api } from '../api/endpoints';
import { useAuth } from '../auth/AuthContext';
import { useToast } from '../components/ToastProvider';
import { Modal, SkeletonCard } from '../components/UiStates';

export function SettingsPage() {
  const { user, logout } = useAuth();
  const { pushToast } = useToast();
  const navigate = useNavigate();

  const [deleteOpen, setDeleteOpen] = useState(false);
  const [password, setPassword] = useState('');
  const [confirmText, setConfirmText] = useState('');
  const [deleting, setDeleting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const consentsQuery = useQuery({
    queryKey: ['account', 'consents'],
    queryFn: api.account.consents,
  });

  const onDelete = async (e: FormEvent) => {
    e.preventDefault();
    setError(null);
    setDeleting(true);
    try {
      await api.account.deleteAccount(password, confirmText);
      await logout();
      pushToast('Your account and all associated data have been permanently deleted.', 'info');
      navigate('/login');
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not delete account.');
    } finally {
      setDeleting(false);
    }
  };

  return (
    <div className="stack" style={{ maxWidth: 760 }}>
      <div className="page-header">
        <div>
          <h1>Account &amp; Privacy</h1>
          <p>Manage your consent records or permanently delete all your data.</p>
        </div>
      </div>

      <div className="card stack">
        <h2 style={{ margin: 0 }}>Profile</h2>
        <div className="grid-2">
          <div><div className="kpi-label">Display Name</div><strong>{user?.displayName}</strong></div>
          <div><div className="kpi-label">Email</div><strong>{user?.email}</strong></div>
          <div>
            <div className="kpi-label">Verification</div>
            <span className={`badge ${user?.emailVerified ? 'badge-success' : 'badge-warning'}`}>
              {user?.emailVerified ? 'Verified' : 'Not verified'}
            </span>
          </div>
          <div><div className="kpi-label">Role</div><span className="badge badge-neutral">{user?.role}</span></div>
        </div>
      </div>

      <div className="card stack">
        <h2 style={{ margin: 0 }}>Consent History</h2>
        {consentsQuery.isLoading ? (
          <SkeletonCard lines={2} />
        ) : (consentsQuery.data ?? []).length === 0 ? (
          <p className="field-hint">No consents recorded yet. Consents are captured before voice interviews start.</p>
        ) : (
          <div className="stack" style={{ gap: 10 }}>
            {consentsQuery.data!.map((c) => (
              <div key={c.consentType} className="row-between" style={{ padding: 10, borderRadius: 8, background: 'var(--surface-subtle)' }}>
                <div>
                  <strong>{c.consentType}</strong>
                  <span className="field-hint" style={{ marginLeft: 8 }}>({c.consentVersion})</span>
                </div>
                <span className={`badge ${c.granted ? 'badge-success' : 'badge-danger'}`}>
                  {c.granted ? 'Granted' : 'Revoked'}
                </span>
              </div>
            ))}
          </div>
        )}
      </div>

      <div className="card stack" style={{ borderColor: '#fecdd3' }}>
        <h2 style={{ margin: 0, color: 'var(--danger)' }}>Delete All My Data</h2>
        <p style={{ margin: 0, fontSize: 14, color: 'var(--text-muted)' }}>
          Permanently erases your account, resumes, extracted skills/projects, interviews, evaluations,
          training attempts, bookmarks, consent records, sessions, and uploaded files.
        </p>
        <div>
          <button type="button" className="btn btn-danger" onClick={() => setDeleteOpen(true)}>
            Delete account &amp; data
          </button>
        </div>
      </div>

      <Modal open={deleteOpen} title="Confirm permanent account deletion" onClose={() => setDeleteOpen(false)}>
        <form className="stack" onSubmit={onDelete}>
          <p style={{ margin: 0, fontSize: 14, color: 'var(--text-muted)' }}>
            This action cannot be undone. Enter your password and type <strong>DELETE MY ACCOUNT</strong> to confirm.
          </p>
          {error && <div className="banner banner-error" role="alert">{error}</div>}
          <div className="field">
            <label htmlFor="del-pw">Password</label>
            <input id="del-pw" type="password" required value={password} onChange={(e) => setPassword(e.target.value)} />
          </div>
          <div className="field">
            <label htmlFor="del-confirm">Type DELETE MY ACCOUNT</label>
            <input id="del-confirm" type="text" required value={confirmText} onChange={(e) => setConfirmText(e.target.value)} />
          </div>
          <div className="row" style={{ justifyContent: 'flex-end' }}>
            <button type="button" className="btn btn-secondary" onClick={() => setDeleteOpen(false)}>Cancel</button>
            <button type="submit" className="btn btn-danger" disabled={deleting || confirmText !== 'DELETE MY ACCOUNT'}>
              {deleting ? 'Deleting…' : 'Permanently Delete'}
            </button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
