import { useState, type FormEvent } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { ApiError, ensureCsrfCookie } from '../api/client';
import { api } from '../api/endpoints';
import { ErrorState } from '../components/UiStates';

export function ResetPasswordPage() {
  const [params] = useSearchParams();
  const token = params.get('token') ?? '';
  const [password, setPassword] = useState('');
  const [done, setDone] = useState(false);
  const [error, setError] = useState<string | null>(token ? null : 'Missing reset token.');
  const [submitting, setSubmitting] = useState(false);

  const onSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setError(null);
    setSubmitting(true);
    try {
      await ensureCsrfCookie();
      await api.auth.resetPassword(token, password);
      setDone(true);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Unable to reset password.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <main className="page-shell" style={{ maxWidth: 460, paddingTop: 80 }}>
      <div className="card stack">
        <h1 style={{ margin: 0, fontSize: 22 }}>Choose a new password</h1>
        {error && <ErrorState message={error} />}
        {done ? (
          <div className="stack">
            <div className="banner banner-success">
              <span>Password updated and old sessions revoked. You can sign in now.</span>
            </div>
            <Link className="btn btn-primary" to="/login">Sign in</Link>
          </div>
        ) : (
          <form className="stack" onSubmit={onSubmit}>
            <div className="field">
              <label htmlFor="rp-password">New password</label>
              <input
                id="rp-password"
                type="password"
                autoComplete="new-password"
                required
                minLength={10}
                maxLength={128}
                value={password}
                onChange={(e) => setPassword(e.target.value)}
              />
              <p className="field-hint">Use 10–128 characters.</p>
            </div>
            <button type="submit" className="btn btn-primary" disabled={submitting || !token}>
              {submitting ? 'Updating…' : 'Update password'}
            </button>
          </form>
        )}
      </div>
    </main>
  );
}
