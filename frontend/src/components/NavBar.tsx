import { NavLink, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';

export function NavBar() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();

  async function handleLogout() {
    try {
      await logout();
    } catch {
      // The session is cleared locally even when the server call fails.
    }
    navigate('/login', { replace: true });
  }

  return (
    <header className="nav-bar">
      <div className="nav-inner container">
        <NavLink to="/" className="brand" aria-label="HR Round Trainer home">
          HR Round <span>Trainer</span>
        </NavLink>
        {user && (
          <nav className="nav-links" aria-label="Main">
            <NavLink to="/" end>
              Questions
            </NavLink>
            <NavLink to="/history">History</NavLink>
            <NavLink to="/progress">Progress</NavLink>
          </nav>
        )}
        {user && (
          <div className="nav-user">
            <span className="nav-name" title={user.email}>
              {user.displayName}
            </span>
            <button type="button" className="btn btn-ghost btn-small" onClick={() => void handleLogout()}>
              Log out
            </button>
          </div>
        )}
      </div>
    </header>
  );
}
