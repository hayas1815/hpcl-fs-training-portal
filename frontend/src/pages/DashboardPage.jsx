import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api, buildQuery } from '../api.js';
import Icon from '../components/Icons.jsx';
import { EmptyState, PageLoader, PhaseBadge, Stars } from '../components/Ui.jsx';
import { fmtDate, frequencyLabel, todayISO } from '../format.js';

export default function DashboardPage() {
  const [data, setData] = useState(null);
  const [error, setError] = useState('');
  const [pendingRequest, setPendingRequest] = useState(null);
  const [pendingTable, setPendingTable] = useState(null);
  const [pendingLoading, setPendingLoading] = useState(false);
  const [pendingError, setPendingError] = useState('');

  useEffect(() => {
    let alive = true;
    api('/dashboard')
      .then((d) => { if (alive) setData(d); })
      .catch((err) => { if (alive) setError(err.message); });
    return () => { alive = false; };
  }, []);

  useEffect(() => {
    if (!pendingRequest) {
      setPendingTable(null);
      setPendingError('');
      setPendingLoading(false);
      return undefined;
    }
    let cancelled = false;
    setPendingLoading(true);
    setPendingError('');
    setPendingTable(null);
    const params = buildQuery({
      asOn: todayISO(),
      trainingTypeId: pendingRequest.trainingTypeId || undefined,
      format: 'json',
    });
    api(`/reports/pending${params}`)
      .then((table) => { if (!cancelled) setPendingTable(table); })
      .catch((err) => { if (!cancelled) setPendingError(err.message); })
      .finally(() => { if (!cancelled) setPendingLoading(false); });
    return () => { cancelled = true; };
  }, [pendingRequest]);

  useEffect(() => {
    if (!pendingRequest) return undefined;
    const onKey = (e) => {
      if (e.key === 'Escape') setPendingRequest(null);
    };
    document.addEventListener('keydown', onKey);
    document.body.classList.add('modal-open');
    return () => {
      document.removeEventListener('keydown', onKey);
      document.body.classList.remove('modal-open');
    };
  }, [pendingRequest]);

  if (error) {
    return <div className="alert alert-danger"><span>{error}</span></div>;
  }
  if (!data) return <PageLoader label="Loading dashboard…" />;

  const totalTargets = data.pendingByProgramme.reduce((sum, p) => sum + p.totalEmployees, 0);
  const totalCompliant = data.pendingByProgramme.reduce((sum, p) => sum + p.compliantCount, 0);

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <h2>Dashboard</h2>
          <p>F&amp;S training overview as on {fmtDate(todayISO())}.</p>
        </div>
        <div className="page-actions">
          <button
            type="button"
            className="btn btn-ghost"
            onClick={() => setPendingRequest({ trainingTypeId: '', label: 'All recurring programmes' })}
          >
            Pending List Report
          </button>
          <Link to="/trainings/new" className="btn btn-primary">New Training Session</Link>
        </div>
      </div>

      <div className="dash-grid">
        <section className="card span-2">
          <p className="panel-note">
            Employees who have never attended the programme, or whose last training date plus the validity period
            falls on or before today. Only attendance marked <b>Present</b> counts as trained.
          </p>
          {data.pendingByProgramme.length === 0 ? (
            <EmptyState icon="shield" title="No recurring programmes" text="Mark a training type as recurring to track pending refreshers." />
          ) : (
            <div className="table-wrap">
              <table className="table table-compact">
                <thead>
                  <tr>
                    <th>Programme</th>
                    <th>Validity</th>
                    <th className="num">In scope</th>
                    <th className="num">Pending</th>
                    <th className="num">Compliant</th>
                    <th>Pending share</th>
                  </tr>
                </thead>
                <tbody>
                  {data.pendingByProgramme.map((p) => {
                    const pct = Math.round(p.pendingPercent);
                    const tone = pct >= 50 ? 'red' : pct >= 25 ? 'amber' : 'green';
                    return (
                      <tr key={p.trainingTypeId}>
                        <td>
                          <button
                            type="button"
                            className="pending-programme-link"
                            onClick={() => setPendingRequest({ trainingTypeId: p.trainingTypeId, label: p.name })}
                          >
                            {p.name}
                          </button>
                        </td>
                        <td className="nowrap">Every {frequencyLabel(p.frequencyMonths)}</td>
                        <td className="num">{p.totalEmployees}</td>
                        <td className="num"><b>{p.pendingCount}</b></td>
                        <td className="num">{p.compliantCount}</td>
                        <td>
                          <div className="pct-cell">
                            <div className="progress"><div className={`progress-bar progress-${tone}`} style={{ width: `${Math.min(100, pct)}%` }} /></div>
                            <span>{pct}%</span>
                          </div>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          )}
          {totalTargets > 0 && (
            <p className="panel-note panel-note-foot">
              Compliance across all recurring programmes: <b>{totalCompliant}</b> of <b>{totalTargets}</b> employee–programme
              pairs are up to date. A refresher becomes due again when <em>last training date + validity period</em> falls on or before the as-on date.
            </p>
          )}
        </section>

        <section className="card">
          <table className="kv-table">
            <tbody>
              <tr><th>Pass rate</th><td><b>{data.passRate}%</b></td></tr>
              <tr><th>Pass mark</th><td>7 correct answers out of 10</td></tr>
              <tr><th>Average feedback</th><td><b>{data.feedbackAverage ? data.feedbackAverage.toFixed(2) : '—'} / 5</b> <Stars value={data.feedbackAverage} size={13} showValue={false} /></td></tr>
              <tr><th>Feedback responses</th><td>{data.totalFeedback}</td></tr>
              <tr><th>Feedback format</th><td>4 star ratings + remarks per response</td></tr>
            </tbody>
          </table>
          <p className="panel-note panel-note-foot">
            Attendance is marked <b>Present</b> only when a participant scores 7/10 or more in the
            online assessment; a lower score is recorded as <b>Absent</b>.
          </p>
        </section>

        <section className="card span-2">
          {data.recentSessions.length === 0 ? (
            <EmptyState icon="calendar" title="No training sessions yet" text="Create a training session to see it here." />
          ) : (
            <div className="table-wrap">
              <table className="table table-compact">
                <thead>
                  <tr>
                    <th>Session</th>
                    <th>Training name</th>
                    <th>Dates</th>
                    <th className="num">Attendance</th>
                    <th className="num">Present</th>
                    <th>Assessment</th>
                  </tr>
                </thead>
                <tbody>
                  {data.recentSessions.map((s) => (
                    <tr key={s.id}>
                      <td>
                        <Link to={`/trainings/${s.id}`} className="link-strong">{s.sessionCode}</Link>
                        <div className="cell-sub"><PhaseBadge session={s} /></div>
                      </td>
                      <td>
                        <Link to={`/trainings/${s.id}`} className="link-plain">{s.trainingName}</Link>
                        <div className="cell-sub">{s.venue}</div>
                      </td>
                      <td className="nowrap">
                        {fmtDate(s.dateFrom)}{s.dateTo !== s.dateFrom ? ` – ${fmtDate(s.dateTo)}` : ''}
                        <div className="cell-sub">{s.duration}</div>
                      </td>
                      <td className="num">{s.totalAttendees}</td>
                      <td className="num">{s.presentCount}</td>
                      <td>
                        <span className={`pill ${s.assessmentReady ? (s.assessmentOpen ? 'pill-green' : 'pill-grey') : 'pill-amber'}`}>
                          {s.assessmentReady ? (s.assessmentOpen ? 'Open' : 'Closed') : `Bank ${s.questionBankCount}/10`}
                        </span>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
          <div className="panel-foot">
            <Link to="/trainings" className="link-more">View all training sessions</Link>
          </div>
        </section>

        <section className="card">
          {data.upcomingSessions.length === 0 ? (
            <EmptyState icon="calendar" title="Nothing scheduled" text="Create a new training session to see it here." />
          ) : (
            <div className="table-wrap">
              <table className="table table-compact">
                <thead>
                  <tr><th>Date</th><th>Programme</th><th className="num">Attendees</th></tr>
                </thead>
                <tbody>
                  {data.upcomingSessions.map((s) => (
                    <tr key={s.id}>
                      <td className="nowrap">{fmtDate(s.dateFrom)}</td>
                      <td>
                        <Link to={`/trainings/${s.id}`} className="link-plain">{s.trainingName}</Link>
                        <div className="cell-sub">{s.duration} · {s.venue}</div>
                      </td>
                      <td className="num">{s.totalAttendees}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>

        <section className="card span-3">
          <div className="table-wrap">
            <table className="table table-compact activity-table">
              <thead>
                <tr>
                  <th>Month</th>
                  {data.monthlyTrend.map((m) => <th key={m.monthKey} className="num">{m.label}</th>)}
                </tr>
              </thead>
              <tbody>
                <tr>
                  <th>Sessions conducted</th>
                  {data.monthlyTrend.map((m) => <td key={m.monthKey} className="num">{m.sessions}</td>)}
                </tr>
                <tr>
                  <th>Employees marked Present</th>
                  {data.monthlyTrend.map((m) => <td key={m.monthKey} className="num">{m.trained}</td>)}
                </tr>
              </tbody>
            </table>
          </div>
        </section>
      </div>

      {pendingRequest && (
        <div className="side-drawer-backdrop" onMouseDown={(e) => { if (e.target === e.currentTarget) setPendingRequest(null); }}>
          <aside className="side-drawer" role="dialog" aria-modal="true" aria-label="Pending List Report">
            <div className="side-drawer-head">
              <div>
                <h3>Pending List Report</h3>
                <p>{pendingRequest.label} · as on {fmtDate(todayISO())}</p>
              </div>
              <button type="button" className="icon-btn" onClick={() => setPendingRequest(null)} aria-label="Close pending list">
                <Icon name="x" size={18} />
              </button>
            </div>
            <div className="side-drawer-body">
              {pendingLoading ? (
                <PageLoader label="Loading pending list…" />
              ) : pendingError ? (
                <div className="alert alert-danger"><Icon name="alert" size={17} /><span>{pendingError}</span></div>
              ) : !pendingTable ? null : (
                <>
                  <div className="side-drawer-summary">
                    <span className="pill pill-blue">{pendingTable.rows.length} pending record{pendingTable.rows.length === 1 ? '' : 's'}</span>
                    <span className="muted">Read-only view</span>
                  </div>
                  {pendingTable.infoLines?.length > 0 && (
                    <div className="report-info side-drawer-info">
                      {pendingTable.infoLines.map((line, i) => <p key={i}>{line}</p>)}
                    </div>
                  )}
                  <div className="table-wrap side-drawer-table-wrap">
                    <table className="table report-table side-drawer-table">
                      <thead>
                        <tr>{pendingTable.columns.map((c, i) => <th key={i}>{c}</th>)}</tr>
                      </thead>
                      <tbody>
                        {pendingTable.rows.length === 0 ? (
                          <tr><td colSpan={pendingTable.columns.length} className="report-empty">No pending records found.</td></tr>
                        ) : pendingTable.rows.map((row, r) => (
                          <tr key={r}>{row.map((cell, c) => <td key={c}>{cell}</td>)}</tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                  {pendingTable.footerRows?.length > 0 && (
                    <div className="report-footers side-drawer-footers">
                      {pendingTable.footerRows.map((row, i) => <p key={i}>{row.filter(Boolean).join('     ')}</p>)}
                    </div>
                  )}
                </>
              )}
            </div>
          </aside>
        </div>
      )}
    </div>
  );
}
