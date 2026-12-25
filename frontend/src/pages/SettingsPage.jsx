import { useState } from 'react';
import { api } from '../api.js';
import { useAuth } from '../auth.jsx';
import Icon from '../components/Icons.jsx';
import { useToast } from '../components/Toast.jsx';
import { Field } from '../components/Ui.jsx';
import { fmtDateTime, initials } from '../format.js';

export default function SettingsPage() {
  const { user } = useAuth();
  const toast = useToast();
  const [form, setForm] = useState({ currentPassword: '', newPassword: '', confirmPassword: '' });
  const [errors, setErrors] = useState({});
  const [saving, setSaving] = useState(false);
  const [show, setShow] = useState(false);

  const set = (name, value) => {
    setForm((f) => ({ ...f, [name]: value }));
    setErrors((e) => ({ ...e, [name]: undefined, form: undefined }));
  };

  const submit = async (e) => {
    e.preventDefault();
    const errs = {};
    if (!form.currentPassword) errs.currentPassword = 'Enter your current password.';
    if (!form.newPassword) errs.newPassword = 'Enter a new password.';
    else if (form.newPassword.length < 8) errs.newPassword = 'New password must be at least 8 characters long.';
    else if (form.newPassword === form.currentPassword) errs.newPassword = 'New password must be different from the current password.';
    if (form.confirmPassword !== form.newPassword) errs.confirmPassword = 'Passwords do not match.';
    setErrors(errs);
    if (Object.keys(errs).length > 0) return;
    setSaving(true);
    try {
      const res = await api('/auth/change-password', {
        method: 'POST',
        body: { currentPassword: form.currentPassword, newPassword: form.newPassword },
      });
      toast.success(res.message || 'Password changed successfully.');
      setForm({ currentPassword: '', newPassword: '', confirmPassword: '' });
      setShow(false);
    } catch (err) {
      const message = err.message || 'Could not change the password.';
      setErrors({ form: message });
      toast.error(message);
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <h2>Settings</h2>
          <p>Your F&amp;S Officer account, password and portal information.</p>
        </div>
      </div>

      <div className="settings-grid">
        <section className="card profile-card">
          <div className="profile-top">
            <div className="avatar avatar-lg">{initials(user?.fullName || user?.username)}</div>
            <div>
              <h3>{user?.fullName || 'F&S Officer'}</h3>
              <p className="muted">@{user?.username}</p>
              <span className="pill pill-blue"><Icon name="shield" size={13} /> {user?.role === 'ROLE_OFFICER' || user?.role === 'OFFICER' || !user?.role ? 'F&S Officer' : user.role}</span>
            </div>
          </div>
          <dl className="summary-list profile-list">
            <div><dt>Username</dt><dd><code>{user?.username || 'fs.officer'}</code></dd></div>
            <div><dt>Role</dt><dd>Fire &amp; Safety Nodal Officer – full access</dd></div>
            <div><dt>Portal</dt><dd>HPCL Fire &amp; Safety Training Management</dd></div>
            <div><dt>Local time</dt><dd>{fmtDateTime(new Date().toISOString())}</dd></div>
          </dl>
          <div className="callout">
            <Icon name="info" size={16} />
            <span>This portal is intended for the designated F&amp;S Nodal Officer. Do not share the officer credentials. Participants only need the session participant link and their 8-digit employee number.</span>
          </div>
        </section>

        <section className="card">
          <div className="card-head">
            <div>
              <h3>Change password</h3>
              <p>Use at least 8 characters. You stay signed in after changing the password.</p>
            </div>
          </div>
          <form className="form-stack" onSubmit={submit} noValidate>
            {errors.form && <div className="alert alert-danger"><Icon name="alert" size={16} /><span>{errors.form}</span></div>}
            <Field label="Current password" required error={errors.currentPassword}>
              <div className="input-icon">
                <Icon name="lock" size={16} />
                <input type={show ? 'text' : 'password'} value={form.currentPassword} onChange={(e) => set('currentPassword', e.target.value)}
                  placeholder="Enter current password" autoComplete="current-password" />
                <button type="button" className="input-trailing" onClick={() => setShow((v) => !v)} aria-label={show ? 'Hide passwords' : 'Show passwords'}>
                  <Icon name={show ? 'eyeOff' : 'eye'} size={17} />
                </button>
              </div>
            </Field>
            <Field label="New password" required error={errors.newPassword} hint="Minimum 8 characters.">
              <div className="input-icon">
                <Icon name="lock" size={16} />
                <input type={show ? 'text' : 'password'} value={form.newPassword} onChange={(e) => set('newPassword', e.target.value)}
                  placeholder="Enter new password" autoComplete="new-password" />
              </div>
            </Field>
            <Field label="Confirm new password" required error={errors.confirmPassword}>
              <div className="input-icon">
                <Icon name="lock" size={16} />
                <input type={show ? 'text' : 'password'} value={form.confirmPassword} onChange={(e) => set('confirmPassword', e.target.value)}
                  placeholder="Re-enter new password" autoComplete="new-password" />
              </div>
            </Field>
            <div className="form-actions">
              <button type="submit" className="btn btn-primary" disabled={saving}>
                {saving ? 'Updating…' : 'Update password'} {!saving && <Icon name="check" size={16} />}
              </button>
              <button type="button" className="btn btn-ghost" disabled={saving}
                onClick={() => { setForm({ currentPassword: '', newPassword: '', confirmPassword: '' }); setErrors({}); }}>Clear</button>
            </div>
          </form>
        </section>

        <section className="card settings-wide">
          <div className="card-head">
            <div>
              <h3>How this portal fits together</h3>
              <p>A quick reference for the officer and for explaining the project.</p>
            </div>
          </div>
          <div className="flow-grid">
            <div className="flow-step">
              <span className="flow-num">1</span>
              <strong>Plan the session</strong>
              <p>Choose the training name, dates, duration (1 hr – 5 days), venue and one or more trainers. Add attendees by searching the employee master or pasting 8-digit employee numbers.</p>
            </div>
            <div className="flow-step">
              <span className="flow-num">2</span>
              <strong>Share the participant link</strong>
              <p>Every session gets a unique link and QR code. Participants verify themselves with their 8-digit employee number; their name, grade, designation, department and section are filled automatically.</p>
            </div>
            <div className="flow-step">
              <span className="flow-num">3</span>
              <strong>Online assessment</strong>
              <p>Each participant gets 10 random questions from that training's active bank, one attempt only. Score 7 or more out of 10 and attendance becomes <b>Present</b>; below 7 it becomes <b>Absent</b>.</p>
            </div>
            <div className="flow-step">
              <span className="flow-num">4</span>
              <strong>Feedback &amp; reports</strong>
              <p>Participants rate trainer, content, duration and facility (1–5 stars) with remarks. Six reports cover employee-wise, training-wise, pending, summary, feedback summary and feedback remarks – as JSON preview, Excel and PDF.</p>
            </div>
          </div>
        </section>
      </div>
    </div>
  );
}
