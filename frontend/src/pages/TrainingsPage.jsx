import { useEffect, useMemo, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { api } from '../api.js';
import Icon from '../components/Icons.jsx';
import { EmptyState, PageLoader, PhaseBadge } from '../components/Ui.jsx';
import { fmtDate, sessionPhase } from '../format.js';

const FILTERS = [
  { key: 'all', label: 'All sessions' },
  { key: 'upcoming', label: 'Upcoming' },
  { key: 'ongoing', label: 'Ongoing' },
  { key: 'completed', label: 'Completed' },
];

export default function TrainingsPage() {
  const navigate = useNavigate();
  const [sessions, setSessions] = useState(null);
  const [error, setError] = useState('');
  const [query, setQuery] = useState('');
  const [filter, setFilter] = useState('all');

  useEffect(() => {
    let alive = true;
    api('/sessions')
      .then((data) => { if (alive) setSessions(data); })
      .catch((err) => { if (alive) setError(err.message); });
    return () => { alive = false; };
  }, []);

  const counts = useMemo(() => {
    const base = { all: 0, upcoming: 0, ongoing: 0, completed: 0 };
    (sessions || []).forEach((s) => {
      base.all += 1;
      base[sessionPhase(s)] += 1;
    });
    return base;
  }, [sessions]);

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    return (sessions || []).filter((s) => {
      if (filter !== 'all' && sessionPhase(s) !== filter) return false;
      if (!q) return true;
      const haystack = [s.sessionCode, s.trainingName, s.venue, ...(s.trainers || [])].join(' ').toLowerCase();
      return haystack.includes(q);
    });
  }, [sessions, query, filter]);

  if (error) {
    return <div className="alert alert-danger"><Icon name="alert" size={17} /><span>{error}</span></div>;
  }
  if (!sessions) return <PageLoader label="Loading training sessions…" />;

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <h2>Training sessions</h2>
          <p>All training programmes scheduled by the Fire &amp; Safety department, with attendance and assessment status.</p>
        </div>
        <div className="page-actions">
          <Link to="/trainings/new" className="btn btn-primary"><Icon name="plus" size={17} /> New Training Session</Link>
        </div>
      </div>

      <div className="toolbar card">
        <div className="search-box">
          <Icon name="search" size={17} />
          <input
            type="search"
            placeholder="Search by training name, session code, venue or trainer…"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            aria-label="Search sessions"
          />
        </div>
        <div className="filter-chips" role="tablist" aria-label="Filter by status">
          {FILTERS.map((f) => (
            <button
              key={f.key}
              type="button"
              role="tab"
              aria-selected={filter === f.key}
              className={`chip ${filter === f.key ? 'active' : ''}`}
              onClick={() => setFilter(f.key)}
            >
              {f.label} <span className="chip-count">{counts[f.key]}</span>
            </button>
          ))}
        </div>
      </div>

      {filtered.length === 0 ? (
        <div className="card">
          <EmptyState
            icon="calendar"
            title={sessions.length === 0 ? 'No training sessions yet' : 'No sessions match your search'}
            text={sessions.length === 0 ? 'Create the first training session to get started.' : 'Try a different search term or filter.'}
            action={sessions.length === 0 ? <Link to="/trainings/new" className="btn btn-primary"><Icon name="plus" size={16} /> New Training Session</Link> : null}
          />
        </div>
      ) : (
        <div className="card table-card">
          <div className="table-wrap">
            <table className="table table-hover">
              <thead>
                <tr>
                  <th>Session</th>
                  <th>Training name</th>
                  <th>Dates &amp; duration</th>
                  <th>Venue</th>
                  <th>Trainer(s)</th>
                  <th className="num">Attendance</th>
                  <th>Assessment</th>
                  <th></th>
                </tr>
              </thead>
              <tbody>
                {filtered.map((s) => (
                  <tr key={s.id} className="clickable" onClick={() => navigate(`/trainings/${s.id}`)}>
                    <td>
                      <Link to={`/trainings/${s.id}`} className="link-strong" onClick={(e) => e.stopPropagation()}>{s.sessionCode}</Link>
                      <div className="cell-sub"><PhaseBadge session={s} /></div>
                    </td>
                    <td>
                      <span className="cell-title">{s.trainingName}</span>
                      {s.otherTraining && <div className="cell-sub"><span className="mini-tag">Other training</span></div>}
                    </td>
                    <td className="nowrap">
                      {fmtDate(s.dateFrom)}{s.dateTo !== s.dateFrom ? ` – ${fmtDate(s.dateTo)}` : ''}
                      <div className="cell-sub">{s.duration} · {s.trainingHours} hrs</div>
                    </td>
                    <td className="cell-venue">{s.venue}</td>
                    <td>
                      <span className="trainer-line" title={(s.trainers || []).join(', ')}>
                        {(s.trainers || []).join(', ')}
                      </span>
                    </td>
                    <td className="num">
                      <span className="att-count">{s.presentCount + s.awaitingCount + s.absentCount}</span>
                      <div className="att-mini">
                        <span className="att-p" title="Present">{s.presentCount} P</span>
                        <span className="att-a" title="Awaiting assessment">{s.awaitingCount} A</span>
                        {s.absentCount > 0 && <span className="att-x" title="Absent">{s.absentCount} X</span>}
                      </div>
                    </td>
                    <td>
                      {s.assessmentReady ? (
                        <span className={`pill ${s.assessmentOpen ? 'pill-green' : 'pill-grey'}`}>{s.assessmentOpen ? 'Open' : 'Closed'}</span>
                      ) : (
                        <span className="pill pill-amber" title="Not enough active questions in the bank yet">{s.questionBankCount}/10 in bank</span>
                      )}
                    </td>
                    <td className="num" onClick={(e) => e.stopPropagation()}>
                      <Link to={`/trainings/${s.id}`} className="btn btn-ghost btn-sm">View <Icon name="chevronRight" size={14} /></Link>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <div className="table-foot-note">Showing {filtered.length} of {sessions.length} sessions · P = Present, A = Awaiting assessment, X = Absent</div>
        </div>
      )}
    </div>
  );
}
