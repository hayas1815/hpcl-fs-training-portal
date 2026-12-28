import { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { api } from '../api.js';
import Icon from '../components/Icons.jsx';
import hpclLogo from '../assets/hpcl-official-logo.jpg';

function extractToken(raw) {
  const value = (raw || '').trim();
  const match = value.match(/[?&]token=([^&\s#]+)/);
  return match ? decodeURIComponent(match[1]) : value;
}

export default function ResetPasswordPage() {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const urlToken = searchParams.get('token') || '';

  const [token, setToken] = useState(urlToken);
  const [tokenInput, setTokenInput] = useState('');
  const [checking, setChecking] = useState(Boolean(urlToken));
  const [tokenInfo, setTokenInfo] = useState(null);
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [done, setDone] = useState(false);

  const checkToken = useCallback(async (rawToken) => {
    const value = extractToken(rawToken);
    if (!value) {
      setTokenInfo({ valid: false, message: 'Enter the reset token from your password reset link.' });
      return;
    }
    setChecking(true);
    setError('');
    try {
      const info = await api(`/auth/reset-password/validate?token=${encodeURIComponent(value)}`, { auth: false });
      setTokenInfo(info);
      if (info.valid) setToken(value);
    } catch (err) {
      setTokenInfo({ valid: false, message: err.message || 'This password reset link could not be verified.' });
    } finally {
      setChecking(false);
    }
  }, []);

  useEffect(() => {
    setToken(urlToken);
    setPassword('');
    setConfirmPassword('');
    setError('');
    setDone(false);
    if (urlToken) checkToken(urlToken);
    else { setTokenInfo(null); setChecking(false); }
  }, [urlToken, checkToken]);

  const submit = async (e) => {
    e.preventDefault();
    setError('');
    if (password.length < 8) {
      setError('New password must be at least 8 characters long.');
      return;
    }
    if (password.length > 72) {
      setError('New password can be at most 72 characters long.');
      return;
    }
    if (password !== confirmPassword) {
      setError('The two passwords do not match.');
      return;
    }
    setBusy(true);
    try {
      await api('/auth/reset-password', {
        method: 'POST',
        body: { token, newPassword: password },
        auth: false,
      });
      setDone(true);
      setPassword('');
      setConfirmPassword('');
    } catch (err) {
      setError(err.message || 'Could not reset the password. Please request a new link.');
    } finally {
      setBusy(false);
    }
  };

  const usesUrlToken = Boolean(urlToken);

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
          <span className="login-masthead-tag">Reset Password</span>
        </div>
      </header>

      <main className="login-body">
        {done ? (
          <div className="login-card">
            <div className="login-card-title">
              <h1>Password updated</h1>
              <p>Your F&amp;S Officer password has been reset successfully. You can now sign in with the new password.</p>
            </div>
            <div className="alert alert-success"><Icon name="checkCircle" size={16} /><span>Password reset successfully.</span></div>
            <div className="login-actions">
              <button type="button" className="btn btn-primary btn-lg" onClick={() => navigate('/login', { replace: true })}>
                Go to login
              </button>
            </div>
          </div>
        ) : (
          <div className="login-card">
            <div className="login-card-title">
              <h1>Reset password</h1>
              <p>Choose a new password for the F&amp;S Officer account. The reset link can be used only once and expires automatically.</p>
            </div>

            {!usesUrlToken && !tokenInfo?.valid && (
              <form
                className="form-stack reset-token-form"
                onSubmit={(e) => { e.preventDefault(); checkToken(tokenInput); }}
                noValidate
              >
                <label className="field">
                  <span className="field-label">Reset link or token</span>
                  <input
                    type="text"
                    value={tokenInput}
                    onChange={(e) => setTokenInput(e.target.value)}
                    placeholder="Paste the reset link or token"
                    autoFocus
                  />
                  <span className="field-hint">Paste the full reset link (or just its token) that was generated for your account.</span>
                </label>
                <button type="submit" className="btn btn-primary" disabled={checking || !tokenInput.trim()}>
                  {checking ? 'Checking…' : 'Continue'}
                </button>
              </form>
            )}

            {checking && (
              <div className="reset-checking"><span className="spinner" aria-hidden="true" /> Verifying reset link…</div>
            )}

            {!checking && usesUrlToken && tokenInfo && !tokenInfo.valid && (
              <div className="form-stack">
                <div className="alert alert-danger"><Icon name="alert" size={16} /><span>{tokenInfo.message || 'This password reset link is invalid or has expired.'}</span></div>
                <p className="field-hint">Request a fresh reset link from the login page using “Forgot password?”.</p>
                <Link to="/login" className="btn btn-primary btn-block">Back to login</Link>
              </div>
            )}

            {!checking && !usesUrlToken && tokenInfo && !tokenInfo.valid && (
              <div className="alert alert-danger"><Icon name="alert" size={16} /><span>{tokenInfo.message}</span></div>
            )}

            {!checking && tokenInfo?.valid && (
              <form className="form-stack" onSubmit={submit} noValidate>
                {tokenInfo.username && (
                  <p className="muted">Resetting password for <b>{tokenInfo.username}</b>.</p>
                )}
                <div className="login-row">
                  <label htmlFor="reset-password">New password<span className="req">*</span></label>
                  <div className="login-pass">
                    <input
                      id="reset-password"
                      type={showPassword ? 'text' : 'password'}
                      value={password}
                      onChange={(e) => { setPassword(e.target.value); setError(''); }}
                      placeholder="At least 8 characters"
                      autoComplete="new-password"
                      autoFocus
                    />
                    <button type="button" className="login-show" onClick={() => setShowPassword((v) => !v)}
                      aria-label={showPassword ? 'Hide password' : 'Show password'}>
                      {showPassword ? 'Hide' : 'Show'}
                    </button>
                  </div>
                </div>
                <div className="login-row">
                  <label htmlFor="reset-confirm">Confirm new password<span className="req">*</span></label>
                  <input
                    id="reset-confirm"
                    type={showPassword ? 'text' : 'password'}
                    value={confirmPassword}
                    onChange={(e) => { setConfirmPassword(e.target.value); setError(''); }}
                    placeholder="Re-enter the new password"
                    autoComplete="new-password"
                  />
                </div>
                {error && <div className="alert alert-danger login-alert"><Icon name="alert" size={15} /><span>{error}</span></div>}
                <div className="login-actions">
                  <button type="submit" className="btn btn-primary btn-lg" disabled={busy}>
                    {busy ? 'Saving…' : 'Set new password'}
                  </button>
                </div>
              </form>
            )}

            <p className="login-participant-link">
              <Link to="/login">Back to officer login</Link>
            </p>
          </div>
        )}

        <p className="login-copy">Fire &amp; Safety Training Management Portal</p>
      </main>

      <footer className="login-footer">
        HPCL Fire &amp; Safety Training Management Portal · For the designated F&amp;S Nodal Officer
      </footer>
    </div>
  );
}
