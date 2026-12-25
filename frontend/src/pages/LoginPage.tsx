import { useState, type FormEvent } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { ApiError } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { ErrorState } from '../components/UiStates';

export function LoginPage() {
  const { login } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const from = (location.state as { from?: string } | null)?.from ?? '/';

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const onSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setError(null);
    setSubmitting(true);
    try {
      await login(email.trim(), password);
      navigate(from, { replace: true });
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Unable to sign in.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="auth-page">
      <aside className="auth-hero" aria-label="AI HR Interview Coach overview">
        <img
          src="/images/hero-coach.webp"
          alt="Minimal illustration of a microphone, audio waveform, resume card, and rating badge"
          width={800}
          height={600}
          decoding="async"
        />
        <div style={{ maxWidth: 420 }}>
          <h2 style={{ margin: '0 0 8px', fontSize: 24 }}>Practice realistic HR interviews with clarity</h2>
          <p style={{ margin: 0, color: 'var(--text-muted)' }}>
            Upload your resume, answer 10–12 tailored questions by voice or text, and improve across
            relevance, clarity, structure, length, and resume consistency.
          </p>
        </div>
      </aside>

      <main className="auth-form-pane">
        <div className="auth-card stack">
          <div className="row">
            <span className="brand-mark" aria-hidden="true">IC</span>
            <strong style={{ fontSize: 18 }}>AI HR Interview Coach</strong>
          </div>
          <div>
            <h1 style={{ margin: '0 0 4px', fontSize: 24 }}>Sign in</h1>
            <p style={{ margin: 0, color: 'var(--text-muted)' }}>Welcome back. Pick up where you left off.</p>
          </div>

          {error && <ErrorState message={error} />}

          <form className="stack" onSubmit={onSubmit}>
            <div className="field">
              <label htmlFor="login-email">Email</label>
              <input
                id="login-email"
                type="email"
                autoComplete="email"
                required
                value={email}
                onChange={(e) => setEmail(e.target.value)}
              />
            </div>
            <div className="field">
              <div className="row-between">
                <label htmlFor="login-password">Password</label>
                <Link to="/forgot-password" style={{ fontSize: 13 }}>Forgot password?</Link>
              </div>
              <input
                id="login-password"
                type="password"
                autoComplete="current-password"
                required
                value={password}
                onChange={(e) => setPassword(e.target.value)}
              />
            </div>
            <button type="submit" className="btn btn-primary" disabled={submitting}>
              {submitting ? 'Signing in…' : 'Sign in'}
            </button>
          </form>

          <p style={{ margin: 0, fontSize: 14, color: 'var(--text-muted)', textAlign: 'center' }}>
            New here? <Link to="/register">Create an account</Link>
          </p>
        </div>
      </main>
    </div>
  );
}
