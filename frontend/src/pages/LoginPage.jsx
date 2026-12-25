import { useState } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth.jsx';
import Icon from '../components/Icons.jsx';
import hpclLogo from '../assets/hpcl-official-logo.png';

export default function LoginPage() {
  const { login, isAuthenticated } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  if (isAuthenticated) {
    return <Navigate to="/dashboard" replace />;
  }

  const submit = async (e) => {
    e.preventDefault();
    setError('');
    if (!username.trim() || !password) {
      setError('Enter your username and password.');
      return;
    }
    setBusy(true);
    try {
      await login(username.trim(), password);
      const target = location.state?.from?.pathname || '/dashboard';
      navigate(target, { replace: true });
    } catch (err) {
      setError(err.message || 'Sign in failed.');
    } finally {
      setBusy(false);
    }
  };

  const fillDemo = () => {
    setUsername('fs.officer');
    setPassword('Fs@12345');
    setError('');
  };

  const clearForm = () => {
    setUsername('');
    setPassword('');
    setError('');
    setShowPassword(false);
  };

  return (
    <div className="login-page hpcl-login">
      <header className="login-masthead hpcl-topbar">
        <div className="login-masthead-inner">
          <div className="office-brand hpcl-brand">
            <img className="office-brand-logo hpcl-logo" src={hpclLogo} alt="HPCL" />
            <span className="office-brand-sep" aria-hidden="true" />
            <span className="office-brand-text"><b>Hindustan Petroleum Corporation Limited</b><small>(A Maharatna Company)</small></span>
          </div>
          <strong className="login-masthead-title">Fire &amp; Safety Training Management</strong>
          <span className="login-masthead-tag">Officer Sign In</span>
        </div>
      </header>

      <main className="login-body">
        <form className="login-card" onSubmit={submit} noValidate>
          <div className="login-card-title">
            <h1>Officer Login</h1>
            <p>Sign in with the designated F&amp;S Officer account to manage training sessions, attendance, online assessments, feedback and reports.</p>
          </div>

          <div className="login-row">
            <label htmlFor="login-username">User Name<span className="req">*</span></label>
            <input
              id="login-username"
              type="text"
              value={username}
              onChange={(e) => { setUsername(e.target.value); setError(''); }}
              placeholder="Enter user name"
              autoComplete="username"
              autoFocus
            />
          </div>
          <div className="login-row">
            <label htmlFor="login-password">Password<span className="req">*</span></label>
            <div className="login-pass">
              <input
                id="login-password"
                type={showPassword ? 'text' : 'password'}
                value={password}
                onChange={(e) => { setPassword(e.target.value); setError(''); }}
                placeholder="Enter password"
                autoComplete="current-password"
              />
              <button type="button" className="login-show" onClick={() => setShowPassword((v) => !v)}
                aria-label={showPassword ? 'Hide password' : 'Show password'}>
                {showPassword ? 'Hide' : 'Show'}
              </button>
            </div>
          </div>

          {error && <div className="alert alert-danger login-alert"><Icon name="alert" size={15} /><span>{error}</span></div>}

          <div className="login-actions">
            <button type="submit" className="btn btn-primary btn-lg" disabled={busy}>
              {busy ? 'Signing in…' : 'Login'}
            </button>
            <button type="button" className="btn btn-red btn-lg" onClick={clearForm} disabled={busy}>
              Clear
            </button>
          </div>

          <div className="demo-box">
            <span>Demo account: <code>fs.officer</code> / <code>Fs@12345</code></span>
            <button type="button" className="link-btn" onClick={fillDemo}>Fill demo login</button>
          </div>
        </form>

        <p className="login-participant-link">
          Are you a participant? <Link to="/participant/wpr-live-demo">Open the participant assessment link</Link>
        </p>
        <p className="login-copy">Fire &amp; Safety Training Management Portal</p>
      </main>

      <footer className="login-footer">
        HPCL Fire &amp; Safety Training Management Portal · For the designated F&amp;S Nodal Officer
      </footer>
    </div>
  );
}
