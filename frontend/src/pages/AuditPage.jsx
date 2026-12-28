import { useCallback, useEffect, useState } from 'react';
import { api } from '../api.js';
import Icon from '../components/Icons.jsx';
import { ConfirmDialog } from '../components/Modal.jsx';
import { useToast } from '../components/Toast.jsx';
import { Badge, EmptyState, PageLoader, Pagination } from '../components/Ui.jsx';
import { fmtDateTime, titleCase } from '../format.js';

const CATEGORIES = [
  { value: '', label: 'All categories' },
  { value: 'SESSION', label: 'Training sessions' },
  { value: 'ATTENDANCE', label: 'Attendance' },
  { value: 'ASSESSMENT', label: 'Assessment' },
  { value: 'FEEDBACK', label: 'Feedback' },
  { value: 'EMPLOYEE', label: 'Employees' },
  { value: 'QUESTION', label: 'Question bank' },
  { value: 'TRAINING_TYPE', label: 'Training types' },
  { value: 'AUTH', label: 'Login & password' },
  { value: 'AUDIT', label: 'Audit / undo' },
];

const CATEGORY_TONES = {
  SESSION: 'info',
  ATTENDANCE: 'success',
  ASSESSMENT: 'violet',
  FEEDBACK: 'warning',
  EMPLOYEE: 'info',
  QUESTION: 'neutral',
  TRAINING_TYPE: 'neutral',
  AUTH: 'warning',
  AUDIT: 'danger',
};

function categoryLabel(value) {
  const found = CATEGORIES.find((c) => c.value === value);
  return found ? found.label : value;
}

function actionLabel(action) {
  if (!action) return '—';
  return titleCase(String(action).replace(/_/g, ' ').toLowerCase());
}

function ToneBadge({ category }) {
  const tone = CATEGORY_TONES[category] || 'neutral';
  return <Badge tone={tone}>{categoryLabel(category)}</Badge>;
}

export default function AuditPage() {
  const toast = useToast();
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [query, setQuery] = useState('');
  const [debouncedQuery, setDebouncedQuery] = useState('');
  const [category, setCategory] = useState('');
  const [onlyUndoable, setOnlyUndoable] = useState(false);
  const [page, setPage] = useState(0);
  const [undoTarget, setUndoTarget] = useState(null);
  const [undoBusy, setUndoBusy] = useState(false);
  const size = 20;

  useEffect(() => {
    const t = setTimeout(() => setDebouncedQuery(query), 300);
    return () => clearTimeout(t);
  }, [query]);

  useEffect(() => { setPage(0); }, [debouncedQuery, category, onlyUndoable]);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const params = new URLSearchParams({ page: String(page), size: String(size) });
      if (debouncedQuery.trim()) params.set('q', debouncedQuery.trim());
      if (category) params.set('category', category);
      if (onlyUndoable) params.set('undoable', 'true');
      const res = await api(`/audit?${params.toString()}`);
      setData(res);
      setError('');
      if (res.content.length === 0 && page > 0 && res.totalPages > 0 && page >= res.totalPages) {
        setPage(res.totalPages - 1);
      }
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [debouncedQuery, category, onlyUndoable, page]);

  useEffect(() => { load(); }, [load]);

  const doUndo = async () => {
    if (!undoTarget) return;
    setUndoBusy(true);
    try {
      const res = await api(`/audit/${undoTarget.id}/undo`, { method: 'POST' });
      toast.success(res.message || 'The action was undone successfully.');
      setUndoTarget(null);
      await load();
    } catch (err) {
      toast.error(err.message);
    } finally {
      setUndoBusy(false);
    }
  };

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <h2>Audit &amp; recovery</h2>
          <p>Every action performed in the portal is recorded here with who did it, when it happened and what changed. Undoable actions can be reverted (or recovered) from the snapshot stored with the entry.</p>
        </div>
      </div>

      <div className="toolbar card audit-toolbar">
        <div className="search-box audit-search">
          <Icon name="search" size={17} />
          <input
            type="search"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Search summary, action, actor or record…"
            aria-label="Search audit log"
          />
        </div>
        <label className="inline-select">
          <span>Category</span>
          <select value={category} onChange={(e) => setCategory(e.target.value)} aria-label="Filter by category">
            {CATEGORIES.map((c) => <option key={c.value} value={c.value}>{c.label}</option>)}
          </select>
        </label>
        <label className="audit-check">
          <input type="checkbox" checked={onlyUndoable} onChange={(e) => setOnlyUndoable(e.target.checked)} />
          <span>Only actions with recovery data</span>
        </label>
        <button type="button" className="btn btn-ghost btn-sm" onClick={load} disabled={loading}>
          <Icon name="refresh" size={15} /> Refresh
        </button>
        {data && <span className="toolbar-count">{data.totalElements} recorded action{data.totalElements === 1 ? '' : 's'}</span>}
      </div>

      {error ? (
        <div className="alert alert-danger"><Icon name="alert" size={17} /><span>{error}</span></div>
      ) : !data ? (
        <PageLoader label="Loading audit log…" />
      ) : data.content.length === 0 ? (
        <div className="card">
          <EmptyState icon="history" title="No audit entries found"
            text="Try a different search or filter. Actions such as creating sessions, adding attendees, assessments and master-data changes appear here as they happen." />
        </div>
      ) : (
        <div className="card table-card">
          <div className={`table-wrap ${loading ? 'table-loading' : ''}`}>
            <table className="table table-hover audit-table">
              <thead>
                <tr>
                  <th style={{ width: 150 }}>When</th>
                  <th>Actor</th>
                  <th>Action</th>
                  <th>Summary</th>
                  <th>Category</th>
                  <th>Status</th>
                  <th></th>
                </tr>
              </thead>
              <tbody>
                {data.content.map((log) => (
                  <tr key={log.id} className={log.undone ? 'audit-row-undone' : ''}>
                    <td className="nowrap">{fmtDateTime(log.occurredAt)}</td>
                    <td><code>{log.actor || 'system'}</code></td>
                    <td>
                      <strong>{actionLabel(log.action)}</strong>
                      {log.entityLabel && <div className="cell-sub">{log.entityLabel}</div>}
                    </td>
                    <td className="audit-summary">{log.summary}</td>
                    <td><ToneBadge category={log.category} /></td>
                    <td className="nowrap">
                      {log.undone ? (
                        <Badge tone="warning">Undone</Badge>
                      ) : log.canUndo ? (
                        <Badge tone="success" dot>Undo available</Badge>
                      ) : (
                        <Badge tone="neutral">Recorded</Badge>
                      )}
                    </td>
                    <td className="num nowrap">
                      {log.canUndo && (
                        <button type="button" className="btn btn-ghost btn-sm" onClick={() => setUndoTarget(log)}>
                          <Icon name="history" size={14} /> Undo
                        </button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <Pagination page={data.page} totalPages={data.totalPages} totalElements={data.totalElements} size={data.size} onChange={setPage} />
        </div>
      )}

      <div className="bank-help card">
        <div className="bank-help-icon"><Icon name="history" size={20} /></div>
        <div>
          <strong>How undo / recovery works</strong>
          <p>
            Actions that can be safely reversed store a snapshot of the affected record(s). Click <b>Undo</b> on an entry to
            restore the previous state — for example a deleted training session is recovered together with its attendance,
            attempts and feedback; a removed attendee is restored with their results; a deleted question or imported batch is
            reverted. Undo actions are themselves recorded as new entries in this log, and each entry can be undone only once.
          </p>
        </div>
      </div>

      {undoTarget && (
        <ConfirmDialog
          title="Undo this action?"
          message={`${undoTarget.summary} — this will reverse the recorded action and add an UNDO entry to the audit log.`}
          confirmLabel={undoBusy ? 'Undoing…' : 'Undo action'}
          danger
          busy={undoBusy}
          onConfirm={doUndo}
          onClose={() => { if (!undoBusy) setUndoTarget(null); }}
        />
      )}
    </div>
  );
}
