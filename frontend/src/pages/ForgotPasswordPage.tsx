import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { ensureCsrfCookie } from '../api/client';
import { api } from '../api/endpoints';

export function ForgotPasswordPage() {
  const [email, setEmail] = useState('');
  const [done, setDone] = useState(false);
  const [submitting, setSubmitting] = useState(false);

  const onSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setSubmitting(true);
    try {
      await ensureCsrfCookie();
      await api.auth.forgotPassword(email.trim());
    } finally {
      setDone(true);
      setSubmitting(false);
    }
  };

  return (
    <main className="page-shell" style={{ maxWidth: 460, paddingTop: 80 }}>
      <div className="card stack">
        <h1 style={{ margin: 0, fontSize: 22 }}>Reset your password</h1>
        {done ? (
          <div className="banner banner-success">
            <span>
              If an account matches that email, a password reset link has been sent (valid for 30 minutes).
            </span>
          </div>
        ) : (
          <form className="stack" onSubmit={onSubmit}>
            <div className="field">
              <label htmlFor="fp-email">Email address</label>
              <input id="fp-email" type="email" required value={email} onChange={(e) => setEmail(e.target.value)} />
            </div>
            <button type="submit" className="btn btn-primary" disabled={submitting}>
              {submitting ? 'Sending…' : 'Send reset link'}
            </button>
          </form>
        )}
        <Link to="/login" style={{ fontSize: 14, textAlign: 'center' }}>Back to sign in</Link>
      </div>
    </main>
  );
}
