import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { api, buildQuery, downloadFile } from '../api.js';
import Icon from '../components/Icons.jsx';
import { useToast } from '../components/Toast.jsx';
import { Field, Spinner } from '../components/Ui.jsx';
import { addMonthsISO, limitEmpSearch, todayISO } from '../format.js';

const TABS = [
  { key: 'employee', label: 'Employee-wise Record', short: 'Employee-wise', icon: 'user', desc: 'All trainings attended by one employee in the selected period.' },
  { key: 'records', label: 'Training Name-wise Record', short: 'Training-wise', icon: 'calendar', desc: 'Employees trained in one programme, with their last training date.' },
  { key: 'pending', label: 'Pending List', short: 'Pending List', icon: 'alert', desc: 'Employees due for a refresher, with RO name, RO email and last training date.' },
  { key: 'summary', label: 'Training Summary', short: 'Summary', icon: 'chart', desc: 'Sessions, employees trained and training hours for the selected period.' },
  { key: 'feedback-summary', label: 'Feedback Summary', short: 'Feedback Summary', icon: 'star', desc: 'Average star ratings for trainer, content, duration and facility.' },
  { key: 'feedback-remarks', label: 'Feedback Remarks', short: 'Feedback Remarks', icon: 'file', desc: 'Participant remarks, training name-wise, for the selected period.' },
];

const DEFAULT_FROM = addMonthsISO(todayISO(), -12);
const DEFAULT_TO = todayISO();

function reportRequest(tab, f) {
  switch (tab) {
    case 'employee':
      return {
        path: '/reports/employee-training',
        params: { empNo: f.empNo, from: f.from, to: f.to },
        valid: Boolean(f.empNo && f.from && f.to),
        error: !f.empNo ? 'Select an employee to generate this report.' : 'Select both From Date and To Date.',
        auto: Boolean(f.empNo),
      };
    case 'records':
      return {
        path: '/reports/training-records',
        params: { trainingTypeId: f.recordsTypeId, from: f.from, to: f.to },
        valid: Boolean(f.recordsTypeId && f.from && f.to),
        error: !f.recordsTypeId ? 'Select a training name to generate this report.' : 'Select both From Date and To Date.',
        auto: Boolean(f.recordsTypeId),
      };
    case 'pending':
      return {
        path: '/reports/pending',
        params: { asOn: f.asOn, trainingTypeId: f.pendingTypeId, department: f.department },
        valid: Boolean(f.asOn),
        error: 'Select the “as on” date.',
        auto: true,
      };
    case 'summary':
      return {
        path: '/reports/training-summary',
        params: { from: f.from, to: f.to },
        valid: Boolean(f.from && f.to),
        error: 'Select both From Date and To Date.',
        auto: true,
      };
    case 'feedback-summary':
      return {
        path: '/reports/feedback-summary',
        params: { from: f.from, to: f.to },
        valid: true,
        error: '',
        auto: true,
      };
    case 'feedback-remarks':
      return {
        path: '/reports/feedback-remarks',
        params: { trainingTypeId: f.remarksTypeId, from: f.from, to: f.to },
        valid: Boolean(f.from && f.to),
        error: 'Select both From Date and To Date.',
        auto: true,
      };
    default:
      return { path: '', params: {}, valid: false, error: 'Unknown report.', auto: false };
  }
}

function ReportPreview({ table }) {
  if (!table) return null;
  return (
    <div className="report-preview">
      <div className="report-preview-head">
        <div>
          <h3>{table.title}</h3>
          {table.subtitle && <p className="report-subtitle">{table.subtitle}</p>}
        </div>
        <span className="pill pill-blue">{table.rows.length} row{table.rows.length === 1 ? '' : 's'}</span>
      </div>
      {table.infoLines?.length > 0 && (
        <div className="report-info">
          {table.infoLines.map((line, i) => <p key={i}>{line}</p>)}
        </div>
      )}
      <div className="table-wrap report-table-wrap">
        <table className="table report-table">
          <thead>
            <tr>{table.columns.map((c, i) => <th key={i}>{c}</th>)}</tr>
          </thead>
          <tbody>
            {table.rows.length === 0 ? (
              <tr><td colSpan={table.columns.length} className="report-empty">No records found for the selected criteria.</td></tr>
            ) : table.rows.map((row, r) => (
              <tr key={r}>{row.map((cell, c) => <td key={c}>{cell}</td>)}</tr>
            ))}
          </tbody>
        </table>
      </div>
      {table.footerRows?.length > 0 && (
        <div className="report-footers">
          {table.footerRows.map((row, i) => <p key={i}>{row.filter(Boolean).join('     ')}</p>)}
        </div>
      )}
    </div>
  );
}

export default function ReportsPage() {
  const toast = useToast();
  const [searchParams] = useSearchParams();
  const paramTab = searchParams.get('tab');
  const paramType = searchParams.get('type') || '';
  const initialTab = TABS.some((t) => t.key === paramTab) ? paramTab : 'employee';

  const [activeTab, setActiveTab] = useState(initialTab);
  const [types, setTypes] = useState([]);
  const [departments, setDepartments] = useState([]);
  const [filters, setFilters] = useState({
    empNo: '', empName: '',
    from: DEFAULT_FROM, to: DEFAULT_TO,
    recordsTypeId: paramType,
    asOn: todayISO(), pendingTypeId: paramType, department: '',
    remarksTypeId: '',
  });
  const [preview, setPreview] = useState(null);
  const [previewLoading, setPreviewLoading] = useState(false);
  const [previewError, setPreviewError] = useState('');
  const [busyFormat, setBusyFormat] = useState('');
  const [autoPreviewRequested, setAutoPreviewRequested] = useState(false);

  // Employee picker state
  const [empQuery, setEmpQuery] = useState('');
  const [empResults, setEmpResults] = useState([]);
  const [empOpen, setEmpOpen] = useState(false);
  const empDebounce = useRef(null);

  useEffect(() => {
    api('/training-types').then(setTypes).catch((err) => toast.error(err.message));
    api('/employees/departments').then(setDepartments).catch(() => {});
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const setFilter = (name, value) => {
    setFilters((f) => ({ ...f, [name]: value }));
    setPreviewError('');
  };

  // Employee search (debounced)
  useEffect(() => {
    clearTimeout(empDebounce.current);
    const q = empQuery.trim();
    if (q.length < 2) { setEmpResults([]); return undefined; }
    empDebounce.current = setTimeout(() => {
      api(`/employees/search?q=${encodeURIComponent(q)}&limit=8`)
        .then(setEmpResults)
        .catch(() => setEmpResults([]));
    }, 280);
    return () => clearTimeout(empDebounce.current);
  }, [empQuery]);

  const req = useMemo(() => reportRequest(activeTab, filters), [activeTab, filters]);

  const loadPreview = useCallback(async (silent = false) => {
    const current = reportRequest(activeTab, filters);
    if (!current.valid) {
      if (!silent) setPreviewError(current.error);
      return;
    }
    setPreviewLoading(true);
    setPreviewError('');
    try {
      const data = await api(`${current.path}${buildQuery({ ...current.params, format: 'json' })}`);
      setPreview(data);
    } catch (err) {
      setPreview(null);
      setPreviewError(err.message);
    } finally {
      setPreviewLoading(false);
    }
  }, [activeTab, filters]);

  // Auto-generate a preview with the default filters when a report tab is opened.
  useEffect(() => {
    setPreview(null);
    setPreviewError('');
    const current = reportRequest(activeTab, filters);
    if (current.valid && current.auto) loadPreview(true);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [activeTab]);

  // Coming from the dashboard with a type pre-selected: refresh when the pending type arrives.
  useEffect(() => {
    if (initialTab === 'pending' && paramType && !autoPreviewRequested) {
      setAutoPreviewRequested(true);
      loadPreview(true);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const runDownload = async (format) => {
    const current = reportRequest(activeTab, filters);
    if (!current.valid) {
      setPreviewError(current.error);
      toast.error(current.error);
      return;
    }
    setBusyFormat(format);
    try {
      const filename = await downloadFile(`${current.path}${buildQuery({ ...current.params, format })}`);
      toast.success(`Downloaded ${format === 'pdf' ? 'PDF' : 'Excel'} report – ${filename}`);
    } catch (err) {
      toast.error(err.message);
    } finally {
      setBusyFormat('');
    }
  };

  const chooseEmployee = (emp) => {
    setFilters((f) => ({ ...f, empNo: emp.empNo, empName: emp.name }));
    setEmpQuery(`${emp.name} (${emp.empNo})`);
    setEmpOpen(false);
    setEmpResults([]);
    setPreviewError('');
  };

  const onEmpQueryChange = (value) => {
    // If the user is editing a selected "Name (empNo)" value, extract the typed part first
    // so employee-number entry stays limited to 8 digits.
    const cleaned = limitEmpSearch(value);
    setEmpQuery(cleaned);
    setEmpOpen(true);
    // Typing a different value clears the earlier selection.
    if (filters.empNo && !cleaned.includes(`(${filters.empNo})`)) {
      setFilters((f) => ({ ...f, empNo: '', empName: '' }));
    }
    // A directly typed 8-digit employee number can be used without picking from the list.
    if (/^\d{8}$/.test(cleaned.trim())) {
      setFilters((f) => ({ ...f, empNo: cleaned.trim(), empName: '' }));
      setPreviewError('');
    }
  };

  const currentTab = TABS.find((t) => t.key === activeTab);
  const recurringTypes = types.filter((t) => t.recurringReport);
  const allTypes = types;

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <h2>Reports</h2>
          <p>Six F&amp;S training reports. Preview the data as a table, then download it as an Excel workbook or a print-ready PDF.</p>
        </div>
      </div>

      <div className="report-tabs" role="tablist" aria-label="Report type">
        {TABS.map((t) => (
          <button key={t.key} type="button" role="tab" aria-selected={activeTab === t.key}
            className={`report-tab ${activeTab === t.key ? 'active' : ''}`} onClick={() => setActiveTab(t.key)}>
            <span className="report-tab-icon"><Icon name={t.icon} size={17} /></span>
            <span className="report-tab-text">
              <strong>{t.short}</strong>
              <em>{t.label}</em>
            </span>
          </button>
        ))}
      </div>

      <div className="card filter-card">
        <div className="filter-head">
          <h3>{currentTab.label}</h3>
          <p>{currentTab.desc}</p>
        </div>

        <div className="filter-grid">
          {activeTab === 'employee' && (
            <Field label="Employee" required hint="Search by name or 8-digit employee number." className="filter-wide">
              <div className="search-box">
                <Icon name="search" size={17} />
                <input
                  type="text"
                  value={empQuery}
                  onChange={(e) => onEmpQueryChange(e.target.value)}
                  onFocus={() => setEmpOpen(true)}
                  onBlur={() => setTimeout(() => setEmpOpen(false), 160)}
                  inputMode={/^\s*\d/.test(empQuery) ? 'numeric' : undefined}
                  placeholder="Type a name or 8-digit employee number, e.g. 90000109 or Rajesh…"
                  aria-label="Select employee"
                />
                {empOpen && empQuery.trim().length >= 2 && !filters.empNo && (
                  <div className="search-dropdown">
                    {empResults.length === 0 ? (
                      <div className="dropdown-empty">No active employee found. Check the name or number.</div>
                    ) : empResults.map((e) => (
                      <button type="button" key={e.empNo} className="dropdown-item" onMouseDown={(ev) => { ev.preventDefault(); chooseEmployee(e); }}>
                        <span className="dd-avatar">{e.name.slice(0, 1)}</span>
                        <span className="dd-text"><strong>{e.name}</strong><em>{e.empNo} · {e.designation} · {e.department}</em></span>
                        <Icon name="check" size={15} />
                      </button>
                    ))}
                  </div>
                )}
              </div>
            </Field>
          )}

          {activeTab === 'records' && (
            <Field label="Training name" required>
              <select value={filters.recordsTypeId} onChange={(e) => setFilter('recordsTypeId', e.target.value)}>
                <option value="">Select training name…</option>
                {allTypes.map((t) => <option key={t.id} value={t.id}>{t.name}</option>)}
              </select>
            </Field>
          )}

          {activeTab === 'pending' && (
            <>
              <Field label="As on date" required>
                <input type="date" value={filters.asOn} onChange={(e) => setFilter('asOn', e.target.value)} />
              </Field>
              <Field label="Programme" hint="Only recurring programmes with a defined frequency can have a pending list.">
                <select value={filters.pendingTypeId} onChange={(e) => setFilter('pendingTypeId', e.target.value)}>
                  <option value="">All {recurringTypes.length} recurring programmes</option>
                  {recurringTypes.map((t) => <option key={t.id} value={t.id}>{t.name}</option>)}
                </select>
              </Field>
              <Field label="Department">
                <select value={filters.department} onChange={(e) => setFilter('department', e.target.value)}>
                  <option value="">All departments</option>
                  {departments.map((d) => <option key={d} value={d}>{d}</option>)}
                </select>
              </Field>
            </>
          )}

          {activeTab === 'feedback-remarks' && (
            <Field label="Training name">
              <select value={filters.remarksTypeId} onChange={(e) => setFilter('remarksTypeId', e.target.value)}>
                <option value="">All trainings</option>
                {allTypes.map((t) => <option key={t.id} value={t.id}>{t.name}</option>)}
              </select>
            </Field>
          )}

          {activeTab !== 'pending' && (
            <>
              <Field label="From Date" required>
                <input type="date" value={filters.from} max={filters.to || undefined} onChange={(e) => setFilter('from', e.target.value)} />
              </Field>
              <Field label="To Date" required error={filters.from && filters.to && filters.to < filters.from ? "'To Date' cannot be earlier than 'From Date'." : undefined}>
                <input type="date" value={filters.to} min={filters.from || undefined} onChange={(e) => setFilter('to', e.target.value)} />
              </Field>
            </>
          )}
        </div>

        <div className="filter-actions">
          <button type="button" className="btn btn-primary" onClick={() => loadPreview()} disabled={previewLoading}>
            {previewLoading ? <Spinner label="Generating…" /> : <><Icon name="eye" size={16} /> Preview report</>}
          </button>
          <button type="button" className="btn btn-success" onClick={() => runDownload('xlsx')} disabled={busyFormat !== ''}>
            <Icon name="download" size={16} /> {busyFormat === 'xlsx' ? 'Preparing Excel…' : 'Download Excel (.xlsx)'}
          </button>
          <button type="button" className="btn btn-danger-soft" onClick={() => runDownload('pdf')} disabled={busyFormat !== ''}>
            <Icon name="download" size={16} /> {busyFormat === 'pdf' ? 'Preparing PDF…' : 'Download PDF'}
          </button>
          {activeTab !== 'pending' && (
            <button type="button" className="btn btn-ghost btn-sm" onClick={() => { setFilter('from', DEFAULT_FROM); setFilter('to', DEFAULT_TO); }}>
              Last 12 months
            </button>
          )}
        </div>
      </div>

      {previewError && (
        <div className="alert alert-danger"><Icon name="alert" size={17} /><span>{previewError}</span></div>
      )}

      <div className="card preview-card">
        {previewLoading && !preview ? (
          <div className="preview-placeholder"><Spinner label="Generating report preview…" /></div>
        ) : preview ? (
          <ReportPreview table={preview} />
        ) : (
          <div className="preview-placeholder">
            <div className="empty-icon"><Icon name="chart" size={26} /></div>
            <h4>Report preview appears here</h4>
            <p>{req.valid ? 'Click “Preview report” to see the data as a table. Use the download buttons above for Excel or PDF.' : (req.error || 'Choose the filters above and click “Preview report”.')}</p>
          </div>
        )}
      </div>

      <div className="bank-help card">
        <div className="bank-help-icon"><Icon name="info" size={20} /></div>
        <div>
          <strong>How the reports are calculated</strong>
          <ul className="report-notes">
            <li>Only attendance marked <b>Present</b> counts as trained. Attendance is Present only when the participant scores <b>7/10 or above</b> in the online assessment (legacy sessions without an online test are recorded Present manually).</li>
            <li><b>Last Training Date</b> is the most recent session date on which the employee attended the programme and was marked Present.</li>
            <li><b>Pending</b> means the employee never cleared the programme or <em>Last Training Date + validity period</em> falls on or before the “as on” date. Each recurring programme is checked for its applicable departments.</li>
            <li><b>Training hours:</b> 1 hr to 4 hrs = 1 to 4 hours; 1 day = 8 hours, so 5 days = 40 hours.</li>
            <li>Excel and PDF files are generated by the server from the same data as the preview.</li>
          </ul>
        </div>
      </div>
    </div>
  );
}
