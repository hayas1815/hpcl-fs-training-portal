import { useCallback, useEffect, useRef, useState } from 'react';
import { api, downloadFile, uploadFile } from '../api.js';
import Icon from '../components/Icons.jsx';
import Modal from '../components/Modal.jsx';
import { useToast } from '../components/Toast.jsx';
import { EmptyState, Field, PageLoader, Pagination } from '../components/Ui.jsx';
import { limitEmpSearch } from '../format.js';

const emptyEmployee = {
  empNo: '', name: '', grade: '', designation: '', department: '', section: '',
  gender: 'Male', email: '', roName: '', roEmail: '',
};

function AddEmployeeModal({ departments, onClose, onSaved }) {
  const toast = useToast();
  const [form, setForm] = useState(emptyEmployee);
  const [errors, setErrors] = useState({});
  const [saving, setSaving] = useState(false);

  const set = (name, value) => {
    setForm((f) => ({ ...f, [name]: value }));
    setErrors((e) => ({ ...e, [name]: undefined, form: undefined }));
  };

  const submit = async () => {
    const e = {};
    if (!/^\d{8}$/.test(form.empNo.trim())) e.empNo = 'Employee number must be exactly 8 digits.';
    if (!form.name.trim()) e.name = 'Employee name is required.';
    if (!form.grade.trim()) e.grade = 'Grade is required.';
    if (!form.designation.trim()) e.designation = 'Designation is required.';
    if (!form.department.trim()) e.department = 'Department is required.';
    if (!form.section.trim()) e.section = 'Section is required.';
    if (!form.gender) e.gender = 'Select gender.';
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email.trim())) e.email = 'Enter a valid email address.';
    if (form.roEmail.trim() && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.roEmail.trim())) e.roEmail = 'Enter a valid RO email address.';
    setErrors(e);
    if (Object.keys(e).length > 0) return;
    setSaving(true);
    try {
      const payload = Object.fromEntries(Object.entries(form).map(([k, v]) => [k, typeof v === 'string' ? v.trim() : v]));
      payload.roName = payload.roName || null;
      payload.roEmail = payload.roEmail || null;
      const saved = await api('/employees', { method: 'POST', body: payload });
      toast.success(`${saved.name} (${saved.empNo}) added to the employee master.`);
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
      title="Add employee"
      subtitle="New employees are available immediately for attendance lists and trainer search."
      onClose={saving ? () => {} : onClose}
      size="lg"
      footer={(
        <>
          <button type="button" className="btn btn-ghost" onClick={onClose} disabled={saving}>Cancel</button>
          <button type="button" className="btn btn-primary" onClick={submit} disabled={saving}>{saving ? 'Saving…' : 'Add employee'}</button>
        </>
      )}
    >
      <div className="form-stack">
        {errors.form && <div className="alert alert-danger"><Icon name="alert" size={16} /><span>{errors.form}</span></div>}
        <div className="form-grid">
          <Field label="Employee number" required error={errors.empNo} hint="Exactly 8 digits, e.g. 90000165">
            <input type="text" inputMode="numeric" maxLength={8} value={form.empNo} onChange={(e) => set('empNo', e.target.value.replace(/\D/g, ''))} placeholder="8-digit number" />
          </Field>
          <Field label="Employee name" required error={errors.name}>
            <input type="text" maxLength={120} value={form.name} onChange={(e) => set('name', e.target.value)} placeholder="Full name" />
          </Field>
          <Field label="Designation" required error={errors.designation}>
            <input type="text" maxLength={120} value={form.designation} onChange={(e) => set('designation', e.target.value)} placeholder="e.g. Safety Officer" />
          </Field>
          <Field label="Grade" required error={errors.grade}>
            <input type="text" maxLength={10} value={form.grade} onChange={(e) => set('grade', e.target.value)} placeholder="e.g. E4" />
          </Field>
          <Field label="Department" required error={errors.department} hint="Pick an existing department or type a new one.">
            <input type="text" list="department-options" maxLength={100} value={form.department} onChange={(e) => set('department', e.target.value)} placeholder="e.g. Operations" />
            <datalist id="department-options">{departments.map((d) => <option key={d} value={d} />)}</datalist>
          </Field>
          <Field label="Section" required error={errors.section}>
            <input type="text" maxLength={100} value={form.section} onChange={(e) => set('section', e.target.value)} placeholder="e.g. CDU/VDU" />
          </Field>
          <Field label="Gender" required error={errors.gender}>
            <select value={form.gender} onChange={(e) => set('gender', e.target.value)}>
              <option>Male</option><option>Female</option><option>Other</option>
            </select>
          </Field>
          <Field label="Email" required error={errors.email}>
            <input type="email" maxLength={120} value={form.email} onChange={(e) => set('email', e.target.value)} placeholder="name@demo.hpcl.in" />
          </Field>
          <Field label="Reporting officer (RO) name" error={errors.roName}>
            <input type="text" maxLength={120} value={form.roName} onChange={(e) => set('roName', e.target.value)} placeholder="Used in the pending list report" />
          </Field>
          <Field label="RO email" error={errors.roEmail}>
            <input type="email" maxLength={120} value={form.roEmail} onChange={(e) => set('roEmail', e.target.value)} placeholder="ro@demo.hpcl.in" />
          </Field>
        </div>
      </div>
    </Modal>
  );
}

export default function EmployeesPage() {
  const toast = useToast();
  const [data, setData] = useState(null);
  const [departments, setDepartments] = useState([]);
  const [query, setQuery] = useState('');
  const [debouncedQuery, setDebouncedQuery] = useState('');
  const [department, setDepartment] = useState('');
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [addOpen, setAddOpen] = useState(false);
  const [importing, setImporting] = useState(false);
  const [importReport, setImportReport] = useState(null);
  const fileRef = useRef(null);
  const size = 10;

  useEffect(() => {
    const t = setTimeout(() => setDebouncedQuery(query), 300);
    return () => clearTimeout(t);
  }, [query]);

  useEffect(() => { setPage(0); }, [debouncedQuery, department]);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const params = new URLSearchParams({ q: debouncedQuery, department, page: String(page), size: String(size) });
      const res = await api(`/employees?${params.toString()}`);
      setData(res);
      setError('');
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [debouncedQuery, department, page]);

  const loadDepartments = useCallback(() => {
    api('/employees/departments').then(setDepartments).catch(() => {});
  }, []);

  useEffect(() => { load(); }, [load]);
  useEffect(() => { loadDepartments(); }, [loadDepartments]);

  const importCsv = async (file) => {
    if (!file) return;
    if (!file.name.toLowerCase().endsWith('.csv')) {
      toast.error('Only .csv files are supported. Download the template to prepare the file.');
      return;
    }
    setImporting(true);
    setImportReport(null);
    try {
      const res = await uploadFile('/employees/import', file);
      setImportReport(res);
      if (res.imported + res.updated > 0) toast.success(`${res.imported} added, ${res.updated} updated${res.skipped ? `, ${res.skipped} skipped` : ''}.`);
      else toast.info('No rows were imported. Check the errors listed.');
      load();
      loadDepartments();
    } catch (err) {
      toast.error(err.message);
    } finally {
      setImporting(false);
      if (fileRef.current) fileRef.current.value = '';
    }
  };

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <h2>Employee master</h2>
          <p>Employee details for attendance, trainer search, assessment and reports. Employee number is the 8-digit key used everywhere.</p>
        </div>
        <div className="page-actions">
          <button type="button" className="btn btn-ghost" onClick={() => downloadFile('/employees/import-template').then((f) => toast.success(`Downloaded ${f}`)).catch((e) => toast.error(e.message))}>
            <Icon name="file" size={16} /> CSV template
          </button>
          <button type="button" className="btn btn-ghost" onClick={() => fileRef.current?.click()} disabled={importing}>
            <Icon name="upload" size={16} /> {importing ? 'Importing…' : 'Import CSV'}
          </button>
          <input ref={fileRef} type="file" accept=".csv,text/csv" hidden onChange={(e) => importCsv(e.target.files?.[0])} />
          <button type="button" className="btn btn-primary" onClick={() => setAddOpen(true)}><Icon name="plus" size={17} /> Add employee</button>
        </div>
      </div>

      {importReport && (
        <div className={`alert ${importReport.errors?.length ? 'alert-warning' : 'alert-success'} alert-dismissible`}>
          <Icon name={importReport.errors?.length ? 'alert' : 'checkCircle'} size={17} />
          <div>
            <strong>{importReport.imported} added, {importReport.updated} updated, {importReport.skipped} skipped.</strong>
            {importReport.errors?.length > 0 && (
              <ul className="alert-list">{importReport.errors.slice(0, 12).map((m, i) => <li key={i}>{m}</li>)}</ul>
            )}
          </div>
          <button type="button" className="alert-close" onClick={() => setImportReport(null)} aria-label="Dismiss"><Icon name="x" size={15} /></button>
        </div>
      )}

      <div className="toolbar card">
        <div className="search-box">
          <Icon name="search" size={17} />
          <input type="search" value={query} onChange={(e) => setQuery(limitEmpSearch(e.target.value))}
            inputMode={/^\s*\d/.test(query) ? 'numeric' : undefined}
            placeholder="Search by 8-digit employee number or name…" aria-label="Search employees" />
        </div>
        <label className="inline-select">
          <span>Department</span>
          <select value={department} onChange={(e) => setDepartment(e.target.value)} aria-label="Filter by department">
            <option value="">All departments</option>
            {departments.map((d) => <option key={d} value={d}>{d}</option>)}
          </select>
        </label>
        {data && <span className="toolbar-count">{data.totalElements} employee{data.totalElements === 1 ? '' : 's'}</span>}
      </div>

      {error ? (
        <div className="alert alert-danger"><Icon name="alert" size={17} /><span>{error}</span></div>
      ) : !data ? (
        <PageLoader label="Loading employees…" />
      ) : data.content.length === 0 ? (
        <div className="card"><EmptyState icon="users" title="No employees found" text="Try a different search or department filter, or add a new employee." /></div>
      ) : (
        <div className="card table-card">
          <div className={`table-wrap ${loading ? 'table-loading' : ''}`}>
            <table className="table table-hover">
              <thead>
                <tr>
                  <th>Employee</th>
                  <th>Designation &amp; grade</th>
                  <th>Department / section</th>
                  <th>Gender</th>
                  <th>Email</th>
                  <th>Reporting officer (RO)</th>
                </tr>
              </thead>
              <tbody>
                {data.content.map((e) => (
                  <tr key={e.empNo}>
                    <td>
                      <strong>{e.name}</strong>
                      <div className="cell-sub"><code>{e.empNo}</code></div>
                    </td>
                    <td>{e.designation}<div className="cell-sub">{e.grade}</div></td>
                    <td>{e.department}<div className="cell-sub">{e.section}</div></td>
                    <td>{e.gender}</td>
                    <td><a href={`mailto:${e.email}`} className="link-plain">{e.email}</a></td>
                    <td>{e.roName || <span className="muted">—</span>}<div className="cell-sub">{e.roEmail || ''}</div></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <Pagination page={data.page} totalPages={data.totalPages} totalElements={data.totalElements} size={data.size} onChange={setPage} />
        </div>
      )}

      <div className="bank-help card">
        <div className="bank-help-icon"><Icon name="info" size={20} /></div>
        <div>
          <strong>CSV import format</strong>
          <p>Header row: <code>empNo,name,grade,designation,department,section,gender,email,roName,roEmail</code>. Existing employee numbers are updated with the new values; invalid rows are skipped with a reason. Use the “CSV template” button for a ready sample file (in Excel, save as <b>CSV UTF-8</b>).</p>
        </div>
      </div>

      {addOpen && (
        <AddEmployeeModal
          departments={departments}
          onClose={() => setAddOpen(false)}
          onSaved={() => { setAddOpen(false); setPage(0); load(); loadDepartments(); }}
        />
      )}
    </div>
  );
}
