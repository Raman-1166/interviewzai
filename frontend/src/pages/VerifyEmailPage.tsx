import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { ApiError } from '../api/client';
import { api } from '../api/endpoints';
import { useAuth } from '../auth/AuthContext';

export function VerifyEmailPage() {
  const [params] = useSearchParams();
  const { refreshUser } = useAuth();
  const token = params.get('token') ?? '';
  const [status, setStatus] = useState<'loading' | 'success' | 'error'>(token ? 'loading' : 'error');
  const [message, setMessage] = useState(token ? 'Verifying your email…' : 'Missing verification token.');

  useEffect(() => {
    if (!token) return;
    let active = true;
    (async () => {
      try {
        await api.auth.verifyEmail(token);
        await refreshUser();
        if (active) {
          setStatus('success');
          setMessage('Your email address is verified! Resume uploads and live interviews are unlocked.');
        }
      } catch (err) {
        if (active) {
          setStatus('error');
          setMessage(err instanceof ApiError ? err.message : 'Verification link is invalid or expired.');
        }
      }
    })();
    return () => {
      active = false;
    };
  }, [token, refreshUser]);

  return (
    <main className="page-shell" style={{ maxWidth: 480, paddingTop: 80 }}>
      <div className="card stack" style={{ textAlign: 'center' }}>
        <h1 style={{ margin: 0, fontSize: 22 }}>Email Verification</h1>
        <div className={`banner ${status === 'success' ? 'banner-success' : status === 'error' ? 'banner-error' : 'banner-info'}`}>
          <span>{message}</span>
        </div>
        <Link className="btn btn-primary" to="/">Go to Dashboard</Link>
      </div>
    </main>
  );
}
