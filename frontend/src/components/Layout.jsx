import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth.jsx';
import { fmtDate, todayISO } from '../format.js';
import Icon from './Icons.jsx';
import hpclLogo from '../assets/hpcl-official-logo.jpg';

const NAV = [
  { to: '/dashboard', label: 'Dashboard' },
  { to: '/trainings', label: 'Training Sessions' },
  { to: '/question-bank', label: 'Question Bank' },
  { to: '/employees', label: 'Employees' },
  { to: '/training-types', label: 'Training Types' },
  { to: '/reports', label: 'Reports' },
  { to: '/audit', label: 'Audit' },
  { to: '/settings', label: 'Settings' },
];

export default function Layout() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();

  const handleLogout = () => {
    logout();
    navigate('/login', { replace: true });
  };

  return (
    <div className="office-shell hpcl-shell">
      <header className="office-topbar hpcl-topbar">
        <div className="office-brand hpcl-brand">
          <img className="office-brand-logo hpcl-logo" src={hpclLogo} alt="HPCL" />
          <span className="office-brand-sep" aria-hidden="true" />
          <span className="office-brand-text"><b>Hindustan Petroleum Corporation Limited</b><small>(A Maharatna Company)</small></span>
        </div>
        <strong className="portal-title">Fire &amp; Safety Training Management</strong>
        <div className="office-topbar-right">
          <span className="office-user"><Icon name="user" size={13} /> {user?.fullName || 'F&S Officer'} ({user?.username || 'fs.officer'})</span>
          <span className="office-date">{fmtDate(todayISO())}</span>
          <button type="button" className="office-logout" onClick={handleLogout} title="Sign out of the portal">
            <Icon name="logout" size={13} /> Sign out
          </button>
        </div>
      </header>

      <nav className="office-menubar" aria-label="Main navigation">
        <div className="office-menubar-inner">
          {NAV.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              className={({ isActive }) => `menu-item ${isActive ? 'active' : ''}`}
            >
              {item.label}
            </NavLink>
          ))}
          <div className="menu-right">
            <a className="menu-link" href="/participant/wpr-live-demo" target="_blank" rel="noreferrer">
              Participant demo <Icon name="external" size={12} />
            </a>
          </div>
        </div>
      </nav>

      <main className="office-content">
        <Outlet />
      </main>

      <footer className="office-footer">
        HPCL Fire &amp; Safety Training Management Portal
      </footer>
    </div>
  );
}
