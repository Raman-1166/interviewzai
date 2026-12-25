import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ApiError } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { ErrorState } from '../components/UiStates';

export function RegisterPage() {
  const { register } = useAuth();
  const navigate = useNavigate();

  const [displayName, setDisplayName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [submitting, setSubmitting] = useState(false);

  const onSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setError(null);
    setFieldErrors({});
    setSubmitting(true);
    try {
      await register(email.trim(), password, displayName.trim());
      navigate('/', { replace: true });
    } catch (err) {
      if (err instanceof ApiError) {
        setError(err.message);
        setFieldErrors(err.fieldErrors);
      } else {
        setError('Unable to create account.');
      }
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
          <h2 style={{ margin: '0 0 8px', fontSize: 24 }}>Built for calm, structured preparation</h2>
          <p style={{ margin: 0, color: 'var(--text-muted)' }}>
            You can browse questions and practice right away after signing up. Verify your email
            anytime to unlock resume uploads and full live interviews.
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
            <h1 style={{ margin: '0 0 4px', fontSize: 24 }}>Create account</h1>
            <p style={{ margin: 0, color: 'var(--text-muted)' }}>Start practicing in under a minute.</p>
          </div>

          {error && <ErrorState message={error} />}

          <form className="stack" onSubmit={onSubmit}>
            <div className="field">
              <label htmlFor="reg-name">Display name</label>
              <input
                id="reg-name"
                type="text"
                autoComplete="name"
                required
                minLength={2}
                maxLength={100}
                value={displayName}
                onChange={(e) => setDisplayName(e.target.value)}
              />
              {fieldErrors.displayName && <p className="field-error">{fieldErrors.displayName}</p>}
            </div>
            <div className="field">
              <label htmlFor="reg-email">Email</label>
              <input
                id="reg-email"
                type="email"
                autoComplete="email"
                required
                value={email}
                onChange={(e) => setEmail(e.target.value)}
              />
              {fieldErrors.email && <p className="field-error">{fieldErrors.email}</p>}
            </div>
            <div className="field">
              <label htmlFor="reg-password">Password</label>
              <input
                id="reg-password"
                type="password"
                autoComplete="new-password"
                required
                minLength={10}
                maxLength={128}
                value={password}
                onChange={(e) => setPassword(e.target.value)}
              />
              <p className="field-hint">Use 10–128 characters (passphrases work great).</p>
              {fieldErrors.password && <p className="field-error">{fieldErrors.password}</p>}
            </div>
            <button type="submit" className="btn btn-primary" disabled={submitting}>
              {submitting ? 'Creating account…' : 'Create account'}
            </button>
          </form>

          <p style={{ margin: 0, fontSize: 14, color: 'var(--text-muted)', textAlign: 'center' }}>
            Already have an account? <Link to="/login">Sign in</Link>
          </p>
        </div>
      </main>
    </div>
  );
}
