import { useState } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { api } from '../api.js';
import { useAuth } from '../auth.jsx';
import Icon from '../components/Icons.jsx';
import Modal from '../components/Modal.jsx';
import hpclLogo from '../assets/hpcl-official-logo.jpg';

export default function LoginPage() {
  const { login, isAuthenticated } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  // Forgot password dialog
  const [forgotOpen, setForgotOpen] = useState(false);
  const [forgotId, setForgotId] = useState('');
  const [forgotBusy, setForgotBusy] = useState(false);
  const [forgotError, setForgotError] = useState('');
  const [forgotResult, setForgotResult] = useState(null);
  const [copied, setCopied] = useState(false);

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

  const openForgot = () => {
    setForgotId(username.trim());
    setForgotError('');
    setForgotResult(null);
    setCopied(false);
    setForgotOpen(true);
  };

  const closeForgot = () => {
    if (forgotBusy) return;
    setForgotOpen(false);
  };

  const submitForgot = async (e) => {
    if (e) e.preventDefault();
    setForgotError('');
    if (!forgotId.trim()) {
      setForgotError('Enter your username or registered email address.');
      return;
    }
    setForgotBusy(true);
    try {
      const res = await api('/auth/forgot-password', {
        method: 'POST',
        body: { identifier: forgotId.trim() },
        auth: false,
      });
      setForgotResult(res);
      setCopied(false);
    } catch (err) {
      setForgotError(err.message || 'Could not prepare a password reset link.');
    } finally {
      setForgotBusy(false);
    }
  };

  const copyResetLink = async () => {
    if (!forgotResult?.resetLink) return;
    try {
      await navigator.clipboard.writeText(forgotResult.resetLink);
      setCopied(true);
    } catch {
      setCopied(false);
    }
  };

  const openResetPage = () => {
    if (!forgotResult?.resetToken) return;
    setForgotOpen(false);
    navigate(`/reset-password?token=${encodeURIComponent(forgotResult.resetToken)}`);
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

          <div className="login-forgot-row">
            <button type="button" className="link-btn" onClick={openForgot}>Forgot password?</button>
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

      {forgotOpen && (
        <Modal
          title="Forgot password"
          subtitle="Recover access to the F&S Officer account"
          onClose={closeForgot}
          size="sm"
          footer={<button type="button" className="btn btn-ghost" onClick={closeForgot} disabled={forgotBusy}>Close</button>}
        >
          {!forgotResult ? (
            <form className="form-stack" onSubmit={submitForgot} noValidate>
              <p className="muted">
                Enter your F&amp;S Officer username or the registered email address. We will prepare a single-use
                password reset link for the account.
              </p>
              <label className="field">
                <span className="field-label">Username or registered email</span>
                <input
                  type="text"
                  value={forgotId}
                  onChange={(e) => { setForgotId(e.target.value); setForgotError(''); }}
                  placeholder="e.g. fs.officer or fs.officer@hpcl.in"
                  autoComplete="username"
                  autoFocus
                />
              </label>
              {forgotError && <div className="alert alert-danger"><Icon name="alert" size={15} /><span>{forgotError}</span></div>}
              <button type="submit" className="btn btn-primary btn-block" disabled={forgotBusy}>
                {forgotBusy ? 'Preparing reset link…' : 'Send reset link'}
              </button>
              <p className="field-hint">
                When email/SMTP delivery is finalized, the reset link is sent to the registered email address only.
                Until then a demo reset link is shown here so you can set a new password immediately.
              </p>
            </form>
          ) : (
            <div className="form-stack">
              <div className={`alert ${forgotResult.mailSent ? 'alert-success' : 'alert-warning'}`}>
                <Icon name={forgotResult.mailSent ? 'checkCircle' : 'info'} size={16} />
                <span>{forgotResult.message}</span>
              </div>

              {forgotResult.demoLinkAvailable && forgotResult.resetLink && (
                <div className="reset-demo-box">
                  <strong><Icon name="mail" size={15} /> Demo reset link (email delivery not configured yet)</strong>
                  <p className="field-hint">This link can be used once and expires automatically. Open it to choose a new password.</p>
                  <div className="reset-link-text"><code>{forgotResult.resetLink}</code></div>
                  <div className="reset-demo-actions">
                    <button type="button" className="btn btn-primary btn-sm" onClick={openResetPage}>
                      <Icon name="lock" size={14} /> Open reset password page
                    </button>
                    <button type="button" className="btn btn-ghost btn-sm" onClick={copyResetLink}>
                      <Icon name="copy" size={14} /> {copied ? 'Copied' : 'Copy link'}
                    </button>
                  </div>
                </div>
              )}

              {forgotResult.mailSent && (
                <p className="muted">Check the registered email inbox for the reset link and open it in this browser.</p>
              )}

              {!forgotResult.mailSent && !forgotResult.demoLinkAvailable && (
                <p className="field-hint">
                  If you do not have access to the registered email, contact the portal administrator to complete the
                  email/SMTP setup or reset the officer credentials.
                </p>
              )}

              <button type="button" className="btn btn-ghost btn-block" onClick={() => { setForgotResult(null); setForgotError(''); }}>
                Request another link
              </button>
            </div>
          )}
        </Modal>
      )}
    </div>
  );
}
