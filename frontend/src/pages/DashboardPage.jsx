import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api.js';
import { EmptyState, PageLoader, PhaseBadge, Stars } from '../components/Ui.jsx';
import { fmtDate, frequencyLabel, pluralize, todayISO } from '../format.js';

export default function DashboardPage() {
  const [data, setData] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    let alive = true;
    api('/dashboard')
      .then((d) => { if (alive) setData(d); })
      .catch((err) => { if (alive) setError(err.message); });
    return () => { alive = false; };
  }, []);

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
          <Link to="/reports?tab=pending" className="btn btn-ghost">Pending List Report</Link>
          <Link to="/trainings/new" className="btn btn-primary">New Training Session</Link>
        </div>
      </div>

      <section className="card">
        <div className="stat-grid">
          <div className="stat-cell">
            <span>Employees in master</span>
            <strong>{data.totalEmployees}</strong>
            <em>Active employees, all departments</em>
          </div>
          <div className="stat-cell">
            <span>Training sessions</span>
            <strong>{data.sessionsThisYear} <small>this year</small></strong>
            <em>{data.totalSessions} sessions on record</em>
          </div>
          <div className="stat-cell">
            <span>Marked Present</span>
            <strong>{data.presentTotal}</strong>
            <em>Scored 7/10 or above in the assessment</em>
          </div>
          <div className="stat-cell">
            <span>Awaiting assessment</span>
            <strong>{data.awaitingTotal}</strong>
            <em>Not attempted the online test yet</em>
          </div>
          <div className="stat-cell">
            <span>Marked Absent</span>
            <strong>{data.absentTotal}</strong>
            <em>Scored below 7/10 in the assessment</em>
          </div>
          <div className="stat-cell stat-cell-alert">
            <span>Pending compliance</span>
            <strong>{data.pendingCompliance}</strong>
            <em>Across {pluralize(data.recurringProgrammes, 'recurring programme')}</em>
          </div>
          <div className="stat-cell">
            <span>Average feedback</span>
            <strong>{data.feedbackAverage ? data.feedbackAverage.toFixed(2) : '—'} <small>/ 5</small></strong>
            <em>{data.totalFeedback} feedback responses</em>
          </div>
        </div>
      </section>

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
                          <Link to={`/reports?tab=pending&type=${p.trainingTypeId}`} className="link-strong">{p.name}</Link>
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
          )}
        </section>

        <section className="card span-3">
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
        </section>
      </div>
    </div>
  );
}
