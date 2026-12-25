import Icon from './Icons.jsx';
import { phaseLabel, sessionPhase, statusLabel } from '../format.js';

export function Spinner({ label }) {
  return (
    <span className="spinner-wrap" role="status">
      <span className="spinner" aria-hidden="true" />
      {label && <span className="spinner-label">{label}</span>}
    </span>
  );
}

export function PageLoader({ label = 'Loading…' }) {
  return (
    <div className="page-loader">
      <span className="spinner spinner-lg" aria-hidden="true" />
      <span>{label}</span>
    </div>
  );
}

export function EmptyState({ icon = 'info', title, text, action }) {
  return (
    <div className="empty-state">
      <div className="empty-icon"><Icon name={icon} size={26} /></div>
      <h4>{title}</h4>
      {text && <p>{text}</p>}
      {action}
    </div>
  );
}

export function Badge({ tone = 'neutral', children, dot = false }) {
  return <span className={`badge badge-${tone}`}>{dot && <i className="badge-dot" />}{children}</span>;
}

export function StatusBadge({ status }) {
  const tone = status === 'PRESENT' ? 'success' : status === 'ABSENT' ? 'danger' : 'warning';
  return <Badge tone={tone} dot>{statusLabel(status)}</Badge>;
}

export function PhaseBadge({ session }) {
  const phase = sessionPhase(session);
  const tone = phase === 'upcoming' ? 'info' : phase === 'ongoing' ? 'success' : 'neutral';
  return <Badge tone={tone} dot>{phaseLabel(phase)}</Badge>;
}

export function Stars({ value = 0, size = 15, showValue = false }) {
  const rounded = Math.round(Number(value) || 0);
  return (
    <span className="stars-display" aria-label={`${Number(value || 0).toFixed(2)} out of 5`}>
      {[1, 2, 3, 4, 5].map((n) => (
        <Icon key={n} name="star" size={size} filled={n <= rounded} strokeWidth={1.6}
          className={n <= rounded ? 'star-on' : 'star-off'} />
      ))}
      {showValue && <b>{Number(value || 0).toFixed(2)}</b>}
    </span>
  );
}

export function StarInput({ label, hint, value, onChange, name }) {
  return (
    <div className="star-input-row">
      <div className="star-input-label">
        <strong>{label}</strong>
        {hint && <span>{hint}</span>}
      </div>
      <div className="star-input" role="radiogroup" aria-label={label}>
        {[1, 2, 3, 4, 5].map((n) => (
          <button
            key={n}
            type="button"
            role="radio"
            aria-checked={value === n}
            aria-label={`${n} star${n > 1 ? 's' : ''} - ${name || label}`}
            className={`star-btn ${n <= value ? 'active' : ''}`}
            onClick={() => onChange(n)}
          >
            <Icon name="star" size={26} filled={n <= value} strokeWidth={1.6} />
          </button>
        ))}
        <span className="star-input-value">{value ? `${value} / 5` : 'Not rated'}</span>
      </div>
    </div>
  );
}

export function Field({ label, hint, error, required, children, className = '' }) {
  return (
    <label className={`field ${className}`}>
      <span className="field-label">{label}{required && <em>*</em>}</span>
      {children}
      {hint && !error && <span className="field-hint">{hint}</span>}
      {error && <span className="field-error">{error}</span>}
    </label>
  );
}

export function Pagination({ page, totalPages, totalElements, size = 10, onChange }) {
  if (!totalPages || totalPages <= 1) {
    return totalElements != null ? <div className="pagination"><span className="muted">{totalElements} record{totalElements === 1 ? '' : 's'}</span></div> : null;
  }
  const from = page * size + 1;
  const to = Math.min((page + 1) * size, totalElements);
  return (
    <div className="pagination">
      <span className="muted">Showing {from}–{to} of {totalElements}</span>
      <div className="pagination-btns">
        <button type="button" className="btn btn-ghost btn-sm" disabled={page === 0} onClick={() => onChange(page - 1)}>
          <Icon name="chevronLeft" size={15} /> Previous
        </button>
        <span className="page-indicator">Page {page + 1} of {totalPages}</span>
        <button type="button" className="btn btn-ghost btn-sm" disabled={page >= totalPages - 1} onClick={() => onChange(page + 1)}>
          Next <Icon name="chevronRight" size={15} />
        </button>
      </div>
    </div>
  );
}
