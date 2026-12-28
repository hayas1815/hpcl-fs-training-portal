import { useCallback, useEffect, useMemo, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { QRCodeCanvas } from 'qrcode.react';
import { api } from '../api.js';
import Icon from '../components/Icons.jsx';
import Modal, { ConfirmDialog } from '../components/Modal.jsx';
import { useToast } from '../components/Toast.jsx';
import { EmptyState, PageLoader, PhaseBadge, Stars, StatusBadge } from '../components/Ui.jsx';
import { fmtDate, fmtDateTime, initials, limitEmpSearch, pluralize } from '../format.js';

async function copyText(text) {
  try {
    if (navigator.clipboard && window.isSecureContext) {
      await navigator.clipboard.writeText(text);
      return true;
    }
  } catch {
    // fall through to legacy copy
  }
  try {
    const ta = document.createElement('textarea');
    ta.value = text;
    ta.style.position = 'fixed';
    ta.style.opacity = '0';
    document.body.appendChild(ta);
    ta.focus();
    ta.select();
    const ok = document.execCommand('copy');
    ta.remove();
    return ok;
  } catch {
    return false;
  }
}

function sessionDateLabel(session) {
  return `${fmtDate(session.dateFrom)}${session.dateTo !== session.dateFrom ? ` – ${fmtDate(session.dateTo)}` : ''}`;
}

function sessionTrainerLabel(session) {
  if (!session.trainers || session.trainers.length === 0) return 'To be announced';
  return session.trainers.map((t) => `${t.name}${t.employeeNo ? ` (${t.employeeNo})` : ' (guest faculty)'}`).join(' · ');
}

function buildTrainerMessage(session) {
  return [
    'HPCL Fire & Safety Training – Trainer Information',
    '',
    `Training: ${session.trainingName}`,
    `Session code: ${session.sessionCode}`,
    `Dates: ${sessionDateLabel(session)}`,
    `Duration: ${session.duration} (${session.trainingHours} training hours)`,
    `Venue: ${session.venue}`,
    `Trainer(s): ${sessionTrainerLabel(session)}`,
    `Participants: ${session.totalAttendees}`,
    '',
    'Assessment: participants answer 10 randomly selected questions; pass mark is 7/10.',
    'Please report to the venue on time and carry the session materials.',
    'For any changes or queries, contact the F&S Nodal Officer.',
  ].join('\n');
}

function buildEmployeeMessage(session, participantUrl) {
  return [
    'HPCL Fire & Safety Training – Participant Information',
    '',
    'You are scheduled to attend:',
    `Training: ${session.trainingName}`,
    `Session code: ${session.sessionCode}`,
    `Dates: ${sessionDateLabel(session)}`,
    `Duration: ${session.duration} (${session.trainingHours} training hours)`,
    `Venue: ${session.venue}`,
    `Trainer(s): ${sessionTrainerLabel(session)}`,
    '',
    'Open your participant link:',
    participantUrl,
    '',
    'Enter your 8-digit employee number to verify your details. Complete the assessment (10 questions, pass mark 7/10) and submit feedback using the same link.',
  ].join('\n');
}

function TrainerShareModal({ session, onClose }) {
  const toast = useToast();
  const [message, setMessage] = useState(() => buildTrainerMessage(session));
  const [trainerEmails, setTrainerEmails] = useState([]);
  const [loadingEmails, setLoadingEmails] = useState(true);

  useEffect(() => {
    let alive = true;
    const empNos = Array.from(new Set((session.trainers || []).map((t) => t.employeeNo).filter(Boolean)));
    if (empNos.length === 0) {
      setTrainerEmails([]);
      setLoadingEmails(false);
      return () => { alive = false; };
    }
    setLoadingEmails(true);
    Promise.allSettled(empNos.map((no) => api(`/employees/${encodeURIComponent(no)}`)))
      .then((results) => {
        if (!alive) return;
        const emails = results
          .filter((r) => r.status === 'fulfilled')
          .map((r) => r.value?.email?.trim())
          .filter(Boolean);
        setTrainerEmails(Array.from(new Set(emails)));
      })
      .finally(() => { if (alive) setLoadingEmails(false); });
    return () => { alive = false; };
  }, [session.id]);

  const subject = encodeURIComponent(`Training session ${session.sessionCode} – ${session.trainingName}`);
  const whatsappHref = `https://wa.me/?text=${encodeURIComponent(message)}`;
  const gmailHref = 'https://mail.google.com/mail/?view=cm&fs=1'
    + (trainerEmails.length > 0 ? `&to=${encodeURIComponent(trainerEmails.join(','))}` : '')
    + `&su=${subject}&body=${encodeURIComponent(message)}`;

  const copyMessage = async () => {
    const ok = await copyText(message);
    if (ok) toast.success('Trainer message copied to clipboard.');
    else toast.error('Could not copy automatically. Select the message text and copy it manually.');
  };

  return (
    <Modal
      title="Share with trainers"
      subtitle={`${session.trainingName} · ${session.sessionCode}`}
      onClose={onClose}
      size="md"
      footer={<button type="button" className="btn btn-primary" onClick={onClose}>Close</button>}
    >
      <div className="form-stack">
        <div className="inline-note share-note">
          <Icon name="users" size={15} />
          <span>This message contains only trainer information – schedule, venue, trainer names, participant count and assessment pass mark. It does not include the employee participant link.</span>
        </div>
        <label className="field">
          <span className="field-label">Message for trainers</span>
          <textarea
            className="share-message"
            rows={13}
            value={message}
            onChange={(e) => setMessage(e.target.value)}
            aria-label="Trainer sharing message"
          />
          <span className="field-hint">You can edit this message before copying or sending it.</span>
        </label>
        <div className="share-actions">
          <button type="button" className="btn btn-primary btn-sm" onClick={copyMessage}>
            <Icon name="copy" size={15} /> Copy message
          </button>
          <a className="btn btn-ghost btn-sm" href={whatsappHref} target="_blank" rel="noreferrer">
            <Icon name="external" size={15} /> WhatsApp
          </a>
          <a className="btn btn-ghost btn-sm" href={gmailHref} target="_blank" rel="noreferrer">
            <Icon name="mail" size={15} /> Email trainers
          </a>
        </div>
        {trainerEmails.length > 0 ? (
          <p className="share-recipient-note">
            Gmail will open with the trainer email{trainerEmails.length > 1 ? 's' : ''} in the recipient field: {trainerEmails.join(', ')}
          </p>
        ) : !loadingEmails ? (
          <p className="share-recipient-note">No trainer email address was found in the employee master. Gmail will open without a recipient so you can enter one manually.</p>
        ) : (
          <p className="share-recipient-note">Looking up trainer email addresses…</p>
        )}
      </div>
    </Modal>
  );
}

function EmployeeShareModal({ session, participantUrl, onClose }) {
  const toast = useToast();
  const [message, setMessage] = useState(() => buildEmployeeMessage(session, participantUrl));
  const attendeeEmails = useMemo(
    () => Array.from(new Set((session.attendees || []).map((a) => a.email?.trim()).filter(Boolean))),
    [session.attendees],
  );

  const copyLink = async () => {
    const ok = await copyText(participantUrl);
    if (ok) toast.success('Participant link copied to clipboard.');
    else toast.error('Could not copy automatically. Select the link text and copy it manually.');
  };

  const copyMessage = async () => {
    const ok = await copyText(message);
    if (ok) toast.success('Employee message copied to clipboard.');
    else toast.error('Could not copy automatically. Select the message text and copy it manually.');
  };

  const subject = encodeURIComponent(`Training session ${session.sessionCode} – ${session.trainingName}`);
  const whatsappHref = `https://wa.me/?text=${encodeURIComponent(message)}`;
  const gmailHref = 'https://mail.google.com/mail/?view=cm&fs=1'
    + (attendeeEmails.length > 0 ? `&bcc=${encodeURIComponent(attendeeEmails.join(','))}` : '')
    + `&su=${subject}&body=${encodeURIComponent(message)}`;

  return (
    <Modal
      title="Share with employees"
      subtitle={`${session.trainingName} · ${session.sessionCode}`}
      onClose={onClose}
      size="md"
      footer={<button type="button" className="btn btn-primary" onClick={onClose}>Close</button>}
    >
      <div className="form-stack">
        <div className="share-grid">
          <div className="share-qr">
            <QRCodeCanvas value={participantUrl} size={196} bgColor="#ffffff" fgColor="#0b2a5b" level="M" marginSize={2} />
            <span className="muted">Scan to open on a phone</span>
          </div>
          <div className="share-info">
            <p><strong>How employees use this link</strong></p>
            <ol className="share-steps">
              <li>Open the link on a phone or computer connected to the same network.</li>
              <li>Enter their <b>8-digit employee number</b> and verify their details.</li>
              <li>Start the assessment: <b>10 random questions</b>, one attempt. Score <b>7 or more</b> to be marked <b>Present</b>.</li>
              <li>Submit feedback (4 ratings + remarks) any time after verifying.</li>
            </ol>
            <div className="share-url"><code>{participantUrl}</code></div>
            <div className="share-actions">
              <button type="button" className="btn btn-primary btn-sm" onClick={copyLink}><Icon name="copy" size={15} /> Copy link</button>
              <a className="btn btn-ghost btn-sm" href={participantUrl} target="_blank" rel="noreferrer"><Icon name="external" size={15} /> Open participant page</a>
            </div>
            {!session.assessmentOpen && <div className="inline-note inline-note-warn"><Icon name="lock" size={14} /> Assessment window is closed – participants can verify and give feedback, but cannot start the test.</div>}
            {!session.assessmentReady && <div className="inline-note inline-note-warn"><Icon name="alert" size={14} /> Question bank has {session.questionBankCount} of {session.requiredQuestions} required questions – the test cannot start yet.</div>}
          </div>
        </div>

        <div className="divider-label"><span>or send the employee information message with the link</span></div>
        <label className="field">
          <span className="field-label">Message for employees</span>
          <textarea
            className="share-message"
            rows={10}
            value={message}
            onChange={(e) => setMessage(e.target.value)}
            aria-label="Employee sharing message"
          />
          <span className="field-hint">You can edit this message before copying or sending it.</span>
        </label>
        <div className="share-actions">
          <button type="button" className="btn btn-primary btn-sm" onClick={copyMessage}>
            <Icon name="copy" size={15} /> Copy message
          </button>
          <a className="btn btn-ghost btn-sm" href={whatsappHref} target="_blank" rel="noreferrer">
            <Icon name="external" size={15} /> WhatsApp
          </a>
          {attendeeEmails.length > 0 && (
            <a className="btn btn-ghost btn-sm" href={gmailHref} target="_blank" rel="noreferrer">
              <Icon name="mail" size={15} /> Email attendees
            </a>
          )}
        </div>
        {attendeeEmails.length > 0 ? (
          <p className="share-recipient-note">
            Gmail will open in a new tab with all {attendeeEmails.length} attendee email address{attendeeEmails.length > 1 ? 'es' : ''} added in BCC so each employee receives the message privately.
          </p>
        ) : (
          <p className="share-recipient-note">No attendee email addresses are available yet. Add attendees with an email address to enable email sharing.</p>
        )}
      </div>
    </Modal>
  );
}

function AddAttendeeModal({ session, onClose, onUpdated }) {
  const toast = useToast();
  const [query, setQuery] = useState('');
  const [results, setResults] = useState([]);
  const [searching, setSearching] = useState(false);
  const [bulkText, setBulkText] = useState('');
  const [busy, setBusy] = useState(false);
  const [report, setReport] = useState(null);
  const [departments, setDepartments] = useState([]);
  const [deptPick, setDeptPick] = useState('');
  const [deptBusy, setDeptBusy] = useState(false);

  useEffect(() => {
    let alive = true;
    api('/employees/departments')
      .then((list) => { if (alive) setDepartments(Array.isArray(list) ? list : []); })
      .catch(() => {});
    return () => { alive = false; };
  }, []);

  useEffect(() => {
    const q = query.trim();
    if (q.length < 2) { setResults([]); return undefined; }
    let alive = true;
    setSearching(true);
    const t = setTimeout(() => {
      api(`/employees/search?q=${encodeURIComponent(q)}&limit=10`)
        .then((list) => { if (alive) setResults(list); })
        .catch(() => { if (alive) setResults([]); })
        .finally(() => { if (alive) setSearching(false); });
    }, 250);
    return () => { alive = false; clearTimeout(t); };
  }, [query]);

  const add = async (empNos, successMessage) => {
    setBusy(true);
    setReport(null);
    try {
      const res = await api(`/sessions/${session.id}/attendance`, { method: 'POST', body: { empNos } });
      onUpdated(res.session);
      setReport({ added: res.added, messages: res.skippedDetails || [] });
      if (res.added > 0) toast.success(successMessage || `${pluralize(res.added, 'attendee')} added.`);
      return res;
    } catch (err) {
      toast.error(err.message);
      return null;
    } finally {
      setBusy(false);
    }
  };

  const addOne = async (emp) => {
    const res = await add([emp.empNo]);
    if (res && res.added > 0) {
      setQuery('');
      setResults([]);
      setReport({ added: res.added, messages: [] });
    }
  };

  const addBulk = async () => {
    const tokens = bulkText.split(/[\s,;]+/).map((s) => s.trim()).filter(Boolean);
    if (tokens.length === 0) {
      toast.info('Enter at least one 8-digit employee number.');
      return;
    }
    const res = await add(tokens);
    if (res && res.added > 0) setBulkText('');
  };

  const addDepartment = async () => {
    if (!deptPick) {
      toast.info('Select a department first.');
      return;
    }
    setDeptBusy(true);
    setReport(null);
    try {
      const list = await api(`/employees/by-department?department=${encodeURIComponent(deptPick)}`);
      if (!list || list.length === 0) {
        setReport({ added: 0, messages: [`No active employees found in ${deptPick}.`] });
        return;
      }
      const existing = new Set(session.attendees.map((a) => a.empNo));
      const fresh = list.filter((e) => !existing.has(e.empNo));
      const messages = [];
      if (list.length > fresh.length) messages.push(`${list.length - fresh.length} employee(s) already on the attendance list`);
      if (fresh.length === 0) {
        setReport({ added: 0, messages });
        toast.info(`All active employees of ${deptPick} are already on the attendance list.`);
        return;
      }
      let added = 0;
      let failed = false;
      for (let i = 0; i < fresh.length; i += 500) {
        const chunk = fresh.slice(i, i + 500).map((e) => e.empNo);
        setBusy(true);
        try {
          const res = await api(`/sessions/${session.id}/attendance`, { method: 'POST', body: { empNos: chunk } });
          onUpdated(res.session);
          added += res.added;
          if (res.skippedDetails?.length) messages.push(...res.skippedDetails);
        } catch (err) {
          toast.error(err.message);
          messages.push(err.message);
          failed = true;
          break;
        } finally {
          setBusy(false);
        }
      }
      setReport({ added, messages });
      if (added > 0) toast.success(`${pluralize(added, 'attendee')} from ${deptPick} added to the attendance list.`);
      else if (!failed) toast.info(`No new employees from ${deptPick} were added.`);
    } catch (err) {
      toast.error(err.message);
    } finally {
      setDeptBusy(false);
    }
  };

  return (
    <Modal
      title="Add attendees"
      subtitle={`${session.sessionCode} · ${session.trainingName}`}
      onClose={busy ? () => {} : onClose}
      size="md"
      footer={<button type="button" className="btn btn-primary" onClick={onClose}>Done</button>}
    >
      <div className="form-stack">
        <label className="field">
          <span className="field-label">Search employee master</span>
          <div className="search-box">
            <Icon name="search" size={17} />
            <input
              type="text"
              autoFocus
              value={query}
              onChange={(e) => setQuery(limitEmpSearch(e.target.value))}
              inputMode={/^\s*\d/.test(query) ? 'numeric' : undefined}
              placeholder="Type a name or 8-digit employee number (at least 2 characters)…"
            />
          </div>
        </label>
        {query.trim().length >= 2 && (
          <div className="result-list">
            {searching && <div className="dropdown-empty">Searching…</div>}
            {!searching && results.length === 0 && <div className="dropdown-empty">No active employee found for “{query.trim()}”.</div>}
            {results.map((e) => {
              const already = session.attendees.some((a) => a.empNo === e.empNo);
              return (
                <div key={e.empNo} className="result-item">
                  <div className="dd-text">
                    <strong>{e.name}</strong>
                    <em>{e.empNo} · {e.designation} · {e.department} · {e.section}</em>
                  </div>
                  <button type="button" className="btn btn-ghost btn-sm" disabled={busy || already} onClick={() => addOne(e)}>
                    {already ? <><Icon name="check" size={14} /> Added</> : <><Icon name="plus" size={14} /> Add</>}
                  </button>
                </div>
              );
            })}
          </div>
        )}

        <div className="divider-label"><span>or add several employees at once</span></div>

        <label className="field">
          <span className="field-label">Paste 8-digit employee numbers</span>
          <textarea rows={3} value={bulkText} onChange={(e) => setBulkText(e.target.value)}
            placeholder="Example: 90000125, 90000126, 90000127" />
          <span className="field-hint">Separate numbers with a space, comma or new line. Unknown or inactive employees are skipped with a reason.</span>
        </label>
        <div>
          <button type="button" className="btn btn-primary" onClick={addBulk} disabled={busy || deptBusy || !bulkText.trim()}>
            {busy ? 'Adding…' : 'Add to attendance list'}
          </button>
        </div>

        <div className="divider-label"><span>or add every employee of a department</span></div>
        <label className="field">
          <span className="field-label">Department</span>
          <div className="dept-add-row">
            <select value={deptPick} onChange={(e) => setDeptPick(e.target.value)} disabled={busy || deptBusy} aria-label="Select department to add all employees">
              <option value="">Select department…</option>
              {departments.map((d) => <option key={d} value={d}>{d}</option>)}
            </select>
            <button type="button" className="btn btn-ghost" onClick={addDepartment} disabled={!deptPick || busy || deptBusy}>
              <Icon name="users" size={15} /> {deptBusy ? 'Adding…' : 'Add whole department'}
            </button>
          </div>
          <span className="field-hint">Adds every active employee of the selected department. Existing attendees and trainers are skipped.</span>
        </label>

        {report && (
          <div className={`alert ${report.messages.length > 0 ? 'alert-warning' : 'alert-success'}`}>
            <Icon name={report.messages.length > 0 ? 'alert' : 'checkCircle'} size={16} />
            <div>
              <strong>{report.added} employee(s) added.</strong>
              {report.messages.length > 0 && (
                <ul className="alert-list">{report.messages.map((m, i) => <li key={i}>{m}</li>)}</ul>
              )}
            </div>
          </div>
        )}
      </div>
    </Modal>
  );
}

export default function TrainingDetailPage() {
  const { id } = useParams();
  const navigate = useNavigate();
  const toast = useToast();

  const [session, setSession] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [tab, setTab] = useState('attendance');
  const [linkOpen, setLinkOpen] = useState(false);
  const [trainerShareOpen, setTrainerShareOpen] = useState(false);
  const [addOpen, setAddOpen] = useState(false);
  const [deleteOpen, setDeleteOpen] = useState(false);
  const [actionBusy, setActionBusy] = useState(false);
  const [resetTarget, setResetTarget] = useState(null);
  const [removeTarget, setRemoveTarget] = useState(null);

  const load = useCallback(async () => {
    try {
      const data = await api(`/sessions/${id}`);
      setSession(data);
      setError('');
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [id]);

  useEffect(() => { setLoading(true); load(); }, [load]);

  const participantUrl = useMemo(() => (session ? `${window.location.origin}/participant/${session.accessToken}` : ''), [session]);

  if (loading) return <PageLoader label="Loading training session…" />;
  if (error || !session) {
    return (
      <div className="page">
        <div className="alert alert-danger"><Icon name="alert" size={17} /><span>{error || 'Training session not found.'}</span></div>
        <Link to="/trainings" className="btn btn-ghost"><Icon name="arrowLeft" size={16} /> Back to sessions</Link>
      </div>
    );
  }

  const copyLink = async () => {
    const ok = await copyText(participantUrl);
    if (ok) toast.success('Participant link copied to clipboard.');
    else toast.error('Could not copy automatically. Select the link text and copy it manually.');
  };

  const toggleAssessment = async () => {
    setActionBusy(true);
    try {
      const updated = await api(`/sessions/${session.id}/assessment-open`, { method: 'PATCH', body: { open: !session.assessmentOpen } });
      setSession(updated);
      toast.success(updated.assessmentOpen ? 'Assessment window is now open.' : 'Assessment window closed. Participants can no longer start the test.');
    } catch (err) {
      toast.error(err.message);
    } finally {
      setActionBusy(false);
    }
  };

  const doDelete = async () => {
    setActionBusy(true);
    try {
      await api(`/sessions/${session.id}`, { method: 'DELETE' });
      toast.success('Training session deleted.');
      navigate('/trainings');
    } catch (err) {
      toast.error(err.message);
      setActionBusy(false);
    }
  };

  const doReset = async () => {
    if (!resetTarget) return;
    setActionBusy(true);
    try {
      const updated = await api(`/sessions/${session.id}/attendance/${resetTarget.id}/reset-attempt`, { method: 'POST' });
      setSession(updated);
      toast.success(`Assessment attempt reset for ${resetTarget.name}. They can take the test again from the participant link.`);
      setResetTarget(null);
    } catch (err) {
      toast.error(err.message);
    } finally {
      setActionBusy(false);
    }
  };

  const doRemoveAttendee = async () => {
    if (!removeTarget) return;
    setActionBusy(true);
    try {
      const updated = await api(`/sessions/${session.id}/attendance/${removeTarget.id}`, { method: 'DELETE' });
      setSession(updated);
      toast.success(`${removeTarget.name} removed from the attendance list.`);
      setRemoveTarget(null);
    } catch (err) {
      toast.error(err.message);
    } finally {
      setActionBusy(false);
    }
  };

  const attempted = session.presentCount + session.absentCount;
  const attemptsSubmitted = session.attendees.filter((a) => a.attemptSubmitted).length;
  const passRate = attempted > 0 ? Math.round((session.presentCount * 1000) / attempted) / 10 : null;
  const fb = session.feedbackSummary;
  const showBankWarning = !session.assessmentReady;

  return (
    <div className="page">
      <div className="detail-head card">
        <div className="detail-head-top">
          <div>
            <Link to="/trainings" className="back-link"><Icon name="arrowLeft" size={15} /> All training sessions</Link>
            <div className="detail-title-row">
              <h2>{session.trainingName}</h2>
              <PhaseBadge session={session} />
              <span className={`pill ${session.assessmentOpen ? 'pill-green' : 'pill-grey'}`}>{session.assessmentOpen ? 'Assessment open' : 'Assessment closed'}</span>
              {session.otherTraining && <span className="mini-tag">Other training</span>}
            </div>
            <p className="detail-code">{session.sessionCode} · created by {session.createdBy || 'fs.officer'} on {fmtDateTime(session.createdAt)}</p>
          </div>
          <div className="detail-actions">
            <Link to={`/trainings/${session.id}/edit`} className="btn btn-ghost"><Icon name="edit" size={16} /> Edit</Link>
            <button type="button" className="btn btn-ghost btn-danger-text" onClick={() => setDeleteOpen(true)}><Icon name="trash" size={16} /> Delete</button>
            <button type="button" className="btn btn-ghost" onClick={() => setTrainerShareOpen(true)}><Icon name="users" size={16} /> Share with trainers</button>
            <button type="button" className="btn btn-primary" onClick={() => setLinkOpen(true)}><Icon name="qr" size={16} /> Share with employees</button>
          </div>
        </div>

        <div className="detail-meta">
          <div><span className="meta-label">Dates</span><strong>{fmtDate(session.dateFrom)}{session.dateTo !== session.dateFrom ? ` – ${fmtDate(session.dateTo)}` : ''}</strong></div>
          <div><span className="meta-label">Duration</span><strong>{session.duration} · {session.trainingHours} hrs</strong></div>
          <div><span className="meta-label">Venue</span><strong>{session.venue}</strong></div>
          <div><span className="meta-label">Frequency</span><strong>{session.recurringReport ? `Refresher every ${session.frequencyMonths / 12} year${session.frequencyMonths / 12 === 1 ? '' : 's'}` : 'One-time programme'}</strong></div>
          <div className="meta-wide"><span className="meta-label">Trainers</span><strong>{session.trainers.map((t) => `${t.name}${t.employeeNo ? ` (${t.employeeNo})` : ' (guest faculty)'}`).join(' · ')}</strong></div>
        </div>

        <div className="link-strip">
          <Icon name="link" size={16} />
          <span className="link-strip-label">Participant link</span>
          <code>{participantUrl}</code>
          <button type="button" className="btn btn-ghost btn-sm" onClick={copyLink}><Icon name="copy" size={15} /> Copy link</button>
          <a className="btn btn-ghost btn-sm" href={participantUrl} target="_blank" rel="noreferrer"><Icon name="external" size={15} /> Open</a>
        </div>
      </div>

      {showBankWarning && (
        <div className="alert alert-warning">
          <Icon name="alert" size={17} />
          <span>
            The question bank for <b>{session.trainingTypeName}</b> has <b>{session.questionBankCount}</b> active question(s); at least <b>{session.requiredQuestions}</b> are needed before participants can start the assessment from this link.
            {' '}<Link to={`/question-bank?type=${session.trainingTypeId}`} className="alert-link">Add questions in the Question Bank <Icon name="arrowRight" size={13} /></Link>
          </span>
        </div>
      )}

      <div className="stat-row">
        <div className="stat-card"><span className="stat-label">Attendees</span><strong>{session.totalAttendees}</strong><small>on the attendance list</small></div>
        <div className="stat-card stat-green"><span className="stat-label">Present</span><strong>{session.presentCount}</strong><small>scored 7/10 or above</small></div>
        <div className="stat-card stat-amber"><span className="stat-label">Awaiting assessment</span><strong>{session.awaitingCount}</strong><small>not attempted yet</small></div>
        <div className="stat-card stat-red"><span className="stat-label">Absent</span><strong>{session.absentCount}</strong><small>scored below 7/10</small></div>
        <div className="stat-card"><span className="stat-label">Pass rate</span><strong>{passRate === null ? '—' : `${passRate}%`}</strong><small>{attemptsSubmitted} attempt(s) submitted</small></div>
        <div className="stat-card"><span className="stat-label">Feedback</span><strong>{session.feedbackCount}</strong><small>{fb.responses > 0 ? `avg ${fb.overallAvg.toFixed(2)} / 5` : 'no responses yet'}</small></div>
      </div>

      <div className="tabs card">
        <div className="tabs-head">
          <button type="button" className={`tab-btn ${tab === 'attendance' ? 'active' : ''}`} onClick={() => setTab('attendance')}>
            <Icon name="clipboard" size={16} /> Attendance &amp; results <span className="tab-count">{session.totalAttendees}</span>
          </button>
          <button type="button" className={`tab-btn ${tab === 'feedback' ? 'active' : ''}`} onClick={() => setTab('feedback')}>
            <Icon name="star" size={16} /> Feedback <span className="tab-count">{session.feedbackCount}</span>
          </button>
          <div className="tabs-head-right">
            {session.assessmentOpen ? (
              <button type="button" className="btn btn-ghost btn-sm" onClick={toggleAssessment} disabled={actionBusy}>
                <Icon name="lock" size={15} /> Close assessment window
              </button>
            ) : (
              <button type="button" className="btn btn-ghost btn-sm" onClick={toggleAssessment} disabled={actionBusy}>
                <Icon name="clock" size={15} /> Reopen assessment window
              </button>
            )}
          </div>
        </div>

        {tab === 'attendance' && (
          <div className="tab-body">
            <div className="tab-toolbar">
              <p className="muted">
                Attendance is <b>Present</b> only when the participant scores 7/10 or more in the online assessment (10 random questions from {session.questionBankCount} active questions).
                {!session.assessmentOpen && ' The assessment window is currently closed.'}
              </p>
              <button type="button" className="btn btn-primary btn-sm" onClick={() => setAddOpen(true)}><Icon name="plus" size={15} /> Add attendees</button>
            </div>

            {session.attendees.length === 0 ? (
              <EmptyState icon="users" title="No attendees yet" text="Add employees to this session to generate their participant experience on the shared link."
                action={<button type="button" className="btn btn-primary" onClick={() => setAddOpen(true)}><Icon name="plus" size={16} /> Add attendees</button>} />
            ) : (
              <div className="table-wrap">
                <table className="table table-hover">
                  <thead>
                    <tr>
                      <th>#</th>
                      <th>Employee</th>
                      <th>Designation &amp; grade</th>
                      <th>Department / section</th>
                      <th>Attendance status</th>
                      <th className="num">Score</th>
                      <th>Attempted at</th>
                      <th>Feedback</th>
                      <th></th>
                    </tr>
                  </thead>
                  <tbody>
                    {session.attendees.map((a, i) => (
                      <tr key={a.id}>
                        <td className="muted">{i + 1}</td>
                        <td>
                          <strong>{a.name}</strong>
                          <div className="cell-sub"><code>{a.empNo}</code> · {a.email}</div>
                        </td>
                        <td>{a.designation}<div className="cell-sub">{a.grade} · {a.gender}</div></td>
                        <td>{a.department}<div className="cell-sub">{a.section}</div></td>
                        <td><StatusBadge status={a.status} /></td>
                        <td className="num">
                          {a.score !== null && a.score !== undefined
                            ? <span className={`score-chip ${a.score >= 7 ? 'score-pass' : 'score-fail'}`}>{a.score}/{a.totalQuestions}</span>
                            : <span className="muted">—</span>}
                        </td>
                        <td className="nowrap">{a.attemptedAt ? fmtDateTime(a.attemptedAt) : <span className="muted">Not attempted</span>}</td>
                        <td>
                          {a.feedbackSubmitted
                            ? <span className="icon-ok" title="Feedback submitted"><Icon name="checkCircle" size={17} /></span>
                            : <span className="muted">—</span>}
                        </td>
                        <td className="num nowrap">
                          {a.attemptSubmitted && (
                            <button type="button" className="btn btn-ghost btn-sm" onClick={() => setResetTarget(a)} title="Clear this attempt so the participant can retake the test">
                              <Icon name="refresh" size={14} /> Reset attempt
                            </button>
                          )}
                          <button type="button" className="icon-btn icon-btn-danger" onClick={() => setRemoveTarget(a)} title="Remove from attendance list" aria-label={`Remove ${a.name}`}>
                            <Icon name="trash" size={16} />
                          </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        )}

        {tab === 'feedback' && (
          <div className="tab-body">
            {session.feedbackCount === 0 ? (
              <EmptyState icon="star" title="No feedback yet"
                text="Participants submit feedback from the same participant link after verifying their employee number. Ratings (trainer, content, duration, facility) and remarks appear here as soon as they submit." />
            ) : (
              <>
                <div className="feedback-summary">
                  <div className="fb-overall">
                    <span className="eyebrow">Overall average</span>
                    <strong>{fb.overallAvg.toFixed(2)} <small>/ 5</small></strong>
                    <Stars value={fb.overallAvg} size={18} />
                    <span className="muted">{fb.responses} response{fb.responses === 1 ? '' : 's'}</span>
                  </div>
                  <div className="fb-bars">
                    {[
                      ['Trainer', fb.trainerAvg],
                      ['Training content', fb.contentAvg],
                      ['Training duration', fb.durationAvg],
                      ['Training facility', fb.facilityAvg],
                    ].map(([label, value]) => (
                      <div key={label} className="fb-bar-row">
                        <span className="fb-bar-label">{label}</span>
                        <div className="progress"><div className="progress-bar progress-blue" style={{ width: `${(value / 5) * 100}%` }} /></div>
                        <span className="fb-bar-value">{value.toFixed(2)}</span>
                      </div>
                    ))}
                  </div>
                </div>

                <div className="feedback-list">
                  {session.feedback.map((f) => (
                    <article key={f.id} className="feedback-card">
                      <div className="feedback-card-head">
                        <div className="avatar avatar-sm">{initials(f.employeeName)}</div>
                        <div>
                          <strong>{f.employeeName}</strong>
                          <div className="cell-sub">{f.empNo} · {f.designation} · {f.department}</div>
                        </div>
                        <span className="muted feedback-time">{fmtDateTime(f.submittedAt)}</span>
                      </div>
                      <div className="rating-grid">
                        <div><span>Trainer</span><Stars value={f.trainerRating} size={14} /><b>{f.trainerRating}/5</b></div>
                        <div><span>Content</span><Stars value={f.contentRating} size={14} /><b>{f.contentRating}/5</b></div>
                        <div><span>Duration</span><Stars value={f.durationRating} size={14} /><b>{f.durationRating}/5</b></div>
                        <div><span>Facility</span><Stars value={f.facilityRating} size={14} /><b>{f.facilityRating}/5</b></div>
                      </div>
                      {f.remarks ? (
                        <blockquote className="feedback-remarks">“{f.remarks}”</blockquote>
                      ) : (
                        <p className="muted feedback-noremarks">No remarks provided.</p>
                      )}
                    </article>
                  ))}
                </div>
              </>
            )}
          </div>
        )}
      </div>

      {trainerShareOpen && (
        <TrainerShareModal session={session} onClose={() => setTrainerShareOpen(false)} />
      )}

      {linkOpen && (
        <EmployeeShareModal session={session} participantUrl={participantUrl} onClose={() => setLinkOpen(false)} />
      )}

      {addOpen && (
        <AddAttendeeModal session={session} onClose={() => setAddOpen(false)} onUpdated={(updated) => setSession(updated)} />
      )}

      {deleteOpen && (
        <ConfirmDialog
          title="Delete this training session?"
          message={`${session.sessionCode} – ${session.trainingName} will be deleted together with its ${pluralize(session.totalAttendees, 'attendance record')}, assessment attempts and feedback. You can recover it later from the Audit section.`}
          confirmLabel="Delete session"
          danger
          busy={actionBusy}
          onConfirm={doDelete}
          onClose={() => setDeleteOpen(false)}
        />
      )}

      {resetTarget && (
        <ConfirmDialog
          title="Reset assessment attempt?"
          message={`This opens an additional retake opportunity for ${resetTarget.name} (${resetTarget.empNo}) – previous score ${resetTarget.score}/${resetTarget.totalQuestions}. Attempt history is retained, and the participant receives fresh questions in preference to questions from the previous attempt.`}
          confirmLabel="Reset attempt"
          busy={actionBusy}
          onConfirm={doReset}
          onClose={() => setResetTarget(null)}
        />
      )}

      {removeTarget && (
        <ConfirmDialog
          title="Remove attendee?"
          message={removeTarget.attemptSubmitted || removeTarget.feedbackSubmitted
            ? `${removeTarget.name} (${removeTarget.empNo}) has already attempted the assessment or given feedback. Removing them will delete their attempt and feedback as well. You can restore them from the Audit section if needed.`
            : `Remove ${removeTarget.name} (${removeTarget.empNo}) from this training session?`}
          confirmLabel="Remove attendee"
          danger
          busy={actionBusy}
          onConfirm={doRemoveAttendee}
          onClose={() => setRemoveTarget(null)}
        />
      )}
    </div>
  );
}
