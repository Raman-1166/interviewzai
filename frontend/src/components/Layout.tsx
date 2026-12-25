import { useState } from 'react';
import { Link, NavLink, Outlet, useNavigate } from 'react-router-dom';
import { api } from '../api/endpoints';
import { useAuth } from '../auth/AuthContext';
import { useToast } from './ToastProvider';

export function Layout() {
  const { user, logout } = useAuth();
  const { pushToast } = useToast();
  const navigate = useNavigate();
  const [menuOpen, setMenuOpen] = useState(false);
  const [resending, setResending] = useState(false);

  const handleLogout = async () => {
    await logout();
    navigate('/login');
  };

  const handleResend = async () => {
    setResending(true);
    try {
      await api.auth.resendVerification();
      pushToast('Verification email sent. Check your inbox (or Mailpit locally).', 'success');
    } catch {
      pushToast('Could not send verification email right now.', 'error');
    } finally {
      setResending(false);
    }
  };

  return (
    <div className="app-shell">
      <a className="skip-link" href="#main-content">Skip to main content</a>

      <header className="navbar">
        <div className="navbar-inner">
          <Link to="/" className="brand" onClick={() => setMenuOpen(false)}>
            <span className="brand-mark" aria-hidden="true">IC</span>
            <span>Interview Coach</span>
          </Link>

          <nav className={`nav-links ${menuOpen ? 'open' : ''}`} aria-label="Primary">
            <NavLink to="/" end className="nav-link" onClick={() => setMenuOpen(false)}>Dashboard</NavLink>
            <NavLink to="/interviews" className="nav-link" onClick={() => setMenuOpen(false)}>Interviews</NavLink>
            <NavLink to="/training" className="nav-link" onClick={() => setMenuOpen(false)}>Training</NavLink>
            <NavLink to="/resumes" className="nav-link" onClick={() => setMenuOpen(false)}>Resume</NavLink>
            <NavLink to="/questions" className="nav-link" onClick={() => setMenuOpen(false)}>Questions</NavLink>
            <NavLink to="/history" className="nav-link" onClick={() => setMenuOpen(false)}>History</NavLink>
            <NavLink to="/bookmarks" className="nav-link" onClick={() => setMenuOpen(false)}>Bookmarks</NavLink>
            {user?.role === 'ADMIN' && (
              <NavLink to="/admin" className="nav-link" onClick={() => setMenuOpen(false)}>Admin</NavLink>
            )}
          </nav>

          <div className="nav-actions">
            <Link to="/settings" className="btn btn-ghost btn-sm" title="Account & Privacy">
              {user?.displayName}
            </Link>
            <button type="button" className="btn btn-secondary btn-sm" onClick={handleLogout}>
              Log out
            </button>
            <button
              type="button"
              className="mobile-menu-btn"
              aria-label="Toggle navigation menu"
              aria-expanded={menuOpen}
              onClick={() => setMenuOpen((v) => !v)}
            >
              ☰
            </button>
          </div>
        </div>
      </header>

      {user && !user.emailVerified && (
        <div className="verification-strip" role="status">
          <div className="verification-strip-inner">
            <span>
              <strong>Verify your email</strong> ({user.email}) to unlock resume uploads and live AI interviews.
              You can browse questions and practice in Training Mode right away.
            </span>
            <button type="button" className="btn btn-secondary btn-sm" onClick={handleResend} disabled={resending}>
              {resending ? 'Sending…' : 'Resend verification email'}
            </button>
          </div>
        </div>
      )}

      <main id="main-content" className="page-shell">
        <Outlet />
      </main>

      <footer className="app-footer">
        AI HR Interview Coach — Keys remain server-side. Optional camera preview never records or stores video.
      </footer>
    </div>
  );
}
