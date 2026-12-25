import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api.js';
import Icon from '../components/Icons.jsx';
import Modal from '../components/Modal.jsx';
import { useToast } from '../components/Toast.jsx';
import { Badge, EmptyState, Field, PageLoader } from '../components/Ui.jsx';
import { frequencyLabel } from '../format.js';

function TypeModal({ initial, departments, onClose, onSaved }) {
  const toast = useToast();
  const isEdit = Boolean(initial?.id);
  const [form, setForm] = useState(() => ({
    name: initial?.name || '',
    recurringReport: initial?.recurringReport || false,
    frequencyMonths: initial?.frequencyMonths ? String(initial.frequencyMonths) : '',
    applicableDepartments: initial?.applicableDepartments || [],
    active: initial ? initial.active : true,
  }));
  const [errors, setErrors] = useState({});
  const [saving, setSaving] = useState(false);
  const isOther = Boolean(initial?.other);
  const isStandard = isEdit && !initial.custom;

  const set = (name, value) => {
    setForm((f) => ({ ...f, [name]: value }));
    setErrors((e) => ({ ...e, [name]: undefined, form: undefined }));
  };

  const toggleDept = (dept) => {
    setForm((f) => ({
      ...f,
      applicableDepartments: f.applicableDepartments.includes(dept)
        ? f.applicableDepartments.filter((d) => d !== dept)
        : [...f.applicableDepartments, dept],
    }));
  };

  const submit = async () => {
    const e = {};
    const name = form.name.trim();
    if (!name) e.name = 'Training name is required.';
    let freq = null;
    if (form.recurringReport) {
      const n = Number(form.frequencyMonths);
      if (!Number.isInteger(n) || n < 1 || n > 120) e.frequencyMonths = 'Enter the validity period in months (1 to 120). For example, 2 years = 24 months.';
      else freq = n;
    } else if (form.frequencyMonths !== '') {
      const n = Number(form.frequencyMonths);
      if (Number.isInteger(n) && n >= 1 && n <= 120) freq = n;
    }
    setErrors(e);
    if (Object.keys(e).length > 0) return;
    setSaving(true);
    try {
      const payload = {
        name,
        frequencyMonths: freq,
        recurringReport: form.recurringReport,
        applicableDepartments: form.recurringReport ? form.applicableDepartments : [],
        active: isOther ? true : form.active,
      };
      const saved = isEdit
        ? await api(`/training-types/${initial.id}`, { method: 'PUT', body: payload })
        : await api('/training-types', { method: 'POST', body: payload });
      toast.success(isEdit ? `Training type “${saved.name}” updated.` : `Training type “${saved.name}” added.`);
      onSaved(saved);
    } catch (err) {
      setErrors((er) => ({ ...er, form: err.message }));
      toast.error(err.message);
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal
      title={isEdit ? 'Edit training type' : 'Add training type'}
      subtitle={isOther ? '“Other training” is the fixed option that lets the officer type a custom training name in a session.' : isStandard ? 'Standard programme from the specification – you can adjust its frequency, applicability and status.' : 'Custom programme added by the F&amp;S department.'}
      onClose={saving ? () => {} : onClose}
      size="md"
      footer={(
        <>
          <button type="button" className="btn btn-ghost" onClick={onClose} disabled={saving}>Cancel</button>
          <button type="button" className="btn btn-primary" onClick={submit} disabled={saving}>{saving ? 'Saving…' : isEdit ? 'Save changes' : 'Add training type'}</button>
        </>
      )}
    >
      <div className="form-stack">
        {errors.form && <div className="alert alert-danger"><Icon name="alert" size={16} /><span>{errors.form}</span></div>}
        <Field label="Training name" required error={errors.name} hint={isOther ? 'Fixed option – cannot be renamed.' : 'Shown in the Training Name dropdown when creating a session.'}>
          <input type="text" maxLength={200} value={form.name} onChange={(e) => set('name', e.target.value)} disabled={isOther} placeholder="e.g. Emergency Response Drill" />
        </Field>

        <div className="toggle-card">
          <label className="check-row">
            <input type="checkbox" checked={form.recurringReport} onChange={(e) => set('recurringReport', e.target.checked)} />
            <span>
              <strong>Recurring programme – include in the pending list</strong>
              <em>Employees become pending again when the last training date plus the validity period falls on or before the “as on” date.</em>
            </span>
          </label>
          {form.recurringReport && (
            <div className="frequency-row">
              <Field label="Validity / frequency" required error={errors.frequencyMonths} hint={Number(form.frequencyMonths) > 0 ? `= ${frequencyLabel(Number(form.frequencyMonths))}` : 'Enter months: 24 = 2 years, 36 = 3 years'}>
                <div className="input-suffix">
                  <input type="number" min="1" max="120" step="1" value={form.frequencyMonths} onChange={(e) => set('frequencyMonths', e.target.value)} placeholder="e.g. 24" />
                  <span>months</span>
                </div>
              </Field>
              <div className="quick-freq">
                {[12, 24, 36].map((m) => (
                  <button key={m} type="button" className={`chip ${Number(form.frequencyMonths) === m ? 'active' : ''}`} onClick={() => set('frequencyMonths', String(m))}>
                    {m} · {frequencyLabel(m)}
                  </button>
                ))}
              </div>
            </div>
          )}
        </div>

        {form.recurringReport && (
          <Field label="Applicable departments" hint="Leave all unticked if the programme applies to every department. Only employees of the ticked departments are counted as pending.">
            <div className="dept-check-grid">
              {departments.map((d) => (
                <label key={d} className="check-pill">
                  <input type="checkbox" checked={form.applicableDepartments.includes(d)} onChange={() => toggleDept(d)} />
                  <span>{d}</span>
                </label>
              ))}
            </div>
            <span className="field-hint">
              {form.applicableDepartments.length === 0 ? 'Currently applies to: All departments' : `Currently applies to: ${form.applicableDepartments.join(', ')}`}
            </span>
          </Field>
        )}

        <label className="check-row check-row-simple">
          <input type="checkbox" checked={form.active} disabled={isOther} onChange={(e) => set('active', e.target.checked)} />
          <span><strong>Active</strong><em>{isOther ? '“Other training” must stay active.' : 'Inactive programmes are hidden from the session form; existing sessions keep working.'}</em></span>
        </label>
      </div>
    </Modal>
  );
}

export default function TrainingTypesPage() {
  const toast = useToast();
  const [types, setTypes] = useState(null);
  const [departments, setDepartments] = useState([]);
  const [error, setError] = useState('');
  const [modal, setModal] = useState(null);

  const load = useCallback(async () => {
    try {
      const [t, d] = await Promise.all([api('/training-types'), api('/employees/departments')]);
      setTypes(t);
      setDepartments(d);
      setError('');
    } catch (err) {
      setError(err.message);
    }
  }, []);

  useEffect(() => { load(); }, [load]);

  if (error) return <div className="alert alert-danger"><Icon name="alert" size={17} /><span>{error}</span></div>;
  if (!types) return <PageLoader label="Loading training types…" />;

  const recurring = types.filter((t) => t.recurringReport);

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <h2>Training types</h2>
          <p>The Training Name dropdown for sessions, the validity period of recurring programmes and the scope of the pending list.</p>
        </div>
        <div className="page-actions">
          <Link to="/question-bank" className="btn btn-ghost"><Icon name="book" size={16} /> Question bank</Link>
          <button type="button" className="btn btn-primary" onClick={() => setModal({ mode: 'add' })}><Icon name="plus" size={17} /> Add training type</button>
        </div>
      </div>

      <div className="info-banner card">
        <div className="info-banner-icon"><Icon name="shield" size={22} /></div>
        <div>
          <strong>{types.length} training programmes configured · {recurring.length} recurring programmes drive the pending list</strong>
          <p>
            The 18 standard programmes from the F&amp;S specification are pre-loaded. Validity periods: Safety &amp; Emergency Preparedness Training – <b>3 years</b>,
            Work Permit Refresher Training – <b>2 years</b>, ISO 45001 Internal Auditor Training – <b>3 years</b>, Refresher Training for F&amp;S Employees – <b>2 years</b>.
            Officers can add new types here; they appear immediately in the Training Name dropdown.
          </p>
        </div>
      </div>

      {types.length === 0 ? (
        <div className="card"><EmptyState icon="tag" title="No training types" text="Add a training type to get started." /></div>
      ) : (
        <div className="card table-card">
          <div className="table-wrap">
            <table className="table table-hover">
              <thead>
                <tr>
                  <th>#</th>
                  <th>Training name</th>
                  <th>Refresher validity</th>
                  <th>Pending list</th>
                  <th>Applicable departments</th>
                  <th className="num">Questions</th>
                  <th>Status</th>
                  <th></th>
                </tr>
              </thead>
              <tbody>
                {types.map((t, i) => (
                  <tr key={t.id} className={t.active ? '' : 'row-muted'}>
                    <td className="muted">{i + 1}</td>
                    <td>
                      <strong>{t.name}</strong>
                      <div className="cell-sub">
                        {t.other ? <Badge tone="info">Other option</Badge> : t.custom ? <Badge tone="violet">Custom</Badge> : <Badge tone="neutral">Standard</Badge>}
                      </div>
                    </td>
                    <td>
                      {t.frequencyMonths ? <><strong>{frequencyLabel(t.frequencyMonths)}</strong><div className="cell-sub">{t.frequencyMonths} months</div></> : <span className="muted">One-time</span>}
                    </td>
                    <td>
                      {t.recurringReport
                        ? <span className="pill pill-blue">Included</span>
                        : <span className="muted">Not tracked</span>}
                    </td>
                    <td className="cell-depts">
                      {t.recurringReport
                        ? (t.applicableDepartments.length === 0 ? 'All departments' : t.applicableDepartments.join(', '))
                        : <span className="muted">—</span>}
                    </td>
                    <td className="num">
                      <Link to={`/question-bank?type=${t.id}`} className={`pill ${t.questionCount >= 10 ? 'pill-green' : t.questionCount > 0 ? 'pill-amber' : 'pill-grey'}`}>
                        {t.questionCount}
                      </Link>
                    </td>
                    <td>{t.active ? <Badge tone="success" dot>Active</Badge> : <Badge tone="danger" dot>Inactive</Badge>}</td>
                    <td className="num">
                      <button type="button" className="btn btn-ghost btn-sm" onClick={() => setModal({ mode: 'edit', type: t })}>
                        <Icon name="edit" size={15} /> Edit
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {modal && (
        <TypeModal
          initial={modal.mode === 'edit' ? modal.type : null}
          departments={departments}
          onClose={() => setModal(null)}
          onSaved={() => { setModal(null); load(); }}
        />
      )}
    </div>
  );
}
