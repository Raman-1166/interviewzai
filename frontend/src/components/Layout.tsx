import { Outlet } from 'react-router-dom';
import { NavBar } from './NavBar';

export function Layout() {
  return (
    <div className="app-shell">
      <NavBar />
      <main id="main" className="container page">
        <Outlet />
      </main>
      <footer className="site-footer">HR Round Trainer &middot; practise, get feedback, improve.</footer>
    </div>
  );
}
