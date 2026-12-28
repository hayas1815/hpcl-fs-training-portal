import { useEffect, useMemo, useRef, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { api } from '../api.js';
import Icon from '../components/Icons.jsx';
import { ConfirmDialog } from '../components/Modal.jsx';
import { useToast } from '../components/Toast.jsx';
import { EmptyState, Field, PageLoader, StatusBadge } from '../components/Ui.jsx';
import { addDaysISO, durationDays, fmtDate, frequencyLabel, limitEmpSearch, pluralize } from '../format.js';

const DURATIONS = ['1 hr', '2 hrs', '3 hrs', '4 hrs', '1 day', '2 days', '3 days', '4 days', '5 days'];
const HOURS = { '1 hr': 1, '2 hrs': 2, '3 hrs': 3, '4 hrs': 4, '1 day': 8, '2 days': 16, '3 days': 24, '4 days': 32, '5 days': 40 };
const VENUES = [
  'F&S Training Hall',
  'HR Training Hall',
  'Maintenance Training Hall',
  'OHC Training Hall',
  'Block B Training Hall',
  'Admin Building 3rd Floor Conference Hall',
  'Other',
];

function useDebounced(value, delay = 250) {
  const [debounced, setDebounced] = useState(value);
  useEffect(() => {
    const t = setTimeout(() => setDebounced(value), delay);
    return () => clearTimeout(t);
  }, [value, delay]);
  return debounced;
}

const emptyForm = {
  trainingTypeId: '',
  customTrainingName: '',
  dateFrom: '',
  dateTo: '',
  duration: '1 day',
  venue: 'F&S Training Hall',
  customVenue: '',
  trainers: [],
};

export default function TrainingFormPage() {
  const { id } = useParams();
  const isEdit = Boolean(id);
  const navigate = useNavigate();
  const toast = useToast();

  const [types, setTypes] = useState([]);
  const [form, setForm] = useState(emptyForm);
  const [dateToManual, setDateToManual] = useState(false);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState('');
  const [errors, setErrors] = useState({});
  const [saving, setSaving] = useState(false);
  const [session, setSession] = useState(null);

  // Trainers
  const [trainerQuery, setTrainerQuery] = useState('');
  const debouncedTrainerQuery = useDebounced(trainerQuery);
  const [trainerResults, setTrainerResults] = useState([]);
  const [trainerOpen, setTrainerOpen] = useState(false);

  // Attendees
  const [empQuery, setEmpQuery] = useState('');
  const debouncedEmpQuery = useDebounced(empQuery);
  const [empResults, setEmpResults] = useState([]);
  const [empOpen, setEmpOpen] = useState(false);
  const [attendees, setAttendees] = useState([]);           // new mode: selected employees
  const [bulkText, setBulkText] = useState('');
  const [bulkBusy, setBulkBusy] = useState(false);
  const [bulkReport, setBulkReport] = useState(null);
  const [attendanceBusy, setAttendanceBusy] = useState(false);
  const [removeTarget, setRemoveTarget] = useState(null);
  const [removeBusy, setRemoveBusy] = useState(false);
  const [departments, setDepartments] = useState([]);
  const [deptPick, setDeptPick] = useState('');
  const [deptBusy, setDeptBusy] = useState(false);
  const formRef = useRef(null);

  useEffect(() => {
    let alive = true;
    api('/employees/departments')
      .then((list) => { if (alive) setDepartments(Array.isArray(list) ? list : []); })
      .catch(() => {});
    return () => { alive = false; };
  }, []);

  // Initial load: training types + (in edit mode) the session.
  useEffect(() => {
    let alive = true;
    setLoading(true);
    const jobs = [api('/training-types')];
    if (isEdit) jobs.push(api(`/sessions/${id}`));
    Promise.all(jobs)
      .then(([typeList, detail]) => {
        if (!alive) return;
        setTypes(typeList);
        if (detail) {
          setSession(detail);
          setForm({
            trainingTypeId: detail.trainingTypeId,
            customTrainingName: detail.customTrainingName || '',
            dateFrom: detail.dateFrom,
            dateTo: detail.dateTo,
            duration: detail.duration,
            venue: VENUES.includes(detail.venue) ? detail.venue : 'Other',
            customVenue: VENUES.includes(detail.venue) ? '' : detail.venue,
            trainers: (detail.trainers || []).map((t) => ({ employeeNo: t.employeeNo, name: t.name })),
          });
          setDateToManual(true);
        }
      })
      .catch((err) => { if (alive) setLoadError(err.message); })
      .finally(() => { if (alive) setLoading(false); });
    return () => { alive = false; };
  }, [id, isEdit]);

  const activeTypes = useMemo(() => types.filter((t) => t.active || t.id === form.trainingTypeId), [types, form.trainingTypeId]);
  const selectedType = useMemo(() => types.find((t) => t.id === form.trainingTypeId) || null, [types, form.trainingTypeId]);
  const isOtherType = Boolean(selectedType?.other);

  // Trainer search
  useEffect(() => {
    const q = debouncedTrainerQuery.trim();
    if (q.length < 2) {
      setTrainerResults([]);
      return undefined;
    }
    let alive = true;
    api(`/employees/search?q=${encodeURIComponent(q)}&limit=8`)
      .then((list) => { if (alive) setTrainerResults(list); })
      .catch(() => { if (alive) setTrainerResults([]); });
    return () => { alive = false; };
  }, [debouncedTrainerQuery]);

  // Attendee search
  useEffect(() => {
    const q = debouncedEmpQuery.trim();
    if (q.length < 2) {
      setEmpResults([]);
      return undefined;
    }
    let alive = true;
    api(`/employees/search?q=${encodeURIComponent(q)}&limit=8`)
      .then((list) => { if (alive) setEmpResults(list); })
      .catch(() => { if (alive) setEmpResults([]); });
    return () => { alive = false; };
  }, [debouncedEmpQuery]);

  const setField = (name, value) => {
    setForm((f) => ({ ...f, [name]: value }));
    setErrors((e) => ({ ...e, [name]: undefined, form: undefined }));
  };

  const onDateFromChange = (value) => {
    setForm((f) => {
      const next = { ...f, dateFrom: value };
      if (value && !dateToManual) {
        next.dateTo = addDaysISO(value, durationDays(f.duration) - 1);
      } else if (value && next.dateTo && next.dateTo < value) {
        next.dateTo = value;
      }
      return next;
    });
    setErrors((e) => ({ ...e, dateFrom: undefined, dateTo: undefined }));
  };

  const onDurationChange = (value) => {
    setDateToManual(false);
    setForm((f) => ({
      ...f,
      duration: value,
      dateTo: f.dateFrom ? addDaysISO(f.dateFrom, durationDays(value) - 1) : f.dateTo,
    }));
    setErrors((e) => ({ ...e, duration: undefined, dateTo: undefined }));
  };

  const onDateToChange = (value) => {
    setDateToManual(true);
    setField('dateTo', value);
  };

  // ---------------- Trainers ----------------
  const addTrainer = (trainer) => {
    setForm((f) => {
      const exists = f.trainers.some((t) => (trainer.employeeNo && t.employeeNo === trainer.employeeNo)
        || (!trainer.employeeNo && !t.employeeNo && t.name.toLowerCase() === trainer.name.toLowerCase()));
      if (exists) {
        toast.info(`${trainer.name} is already added as a trainer.`);
        return f;
      }
      return { ...f, trainers: [...f.trainers, trainer] };
    });
    setErrors((e) => ({ ...e, trainers: undefined }));
    setTrainerQuery('');
    setTrainerResults([]);
    setTrainerOpen(false);
  };

  const addTypedTrainer = () => {
    const name = trainerQuery.trim();
    if (name.length < 2) {
      setErrors((e) => ({ ...e, trainerQuery: 'Type at least 2 characters of the trainer name.' }));
      return;
    }
    addTrainer({ employeeNo: null, name });
  };

  const onTrainerKeyDown = (e) => {
    if (e.key === 'Enter') {
      e.preventDefault();
      if (trainerResults.length > 0) addTrainer({ employeeNo: trainerResults[0].empNo, name: trainerResults[0].name });
      else addTypedTrainer();
    }
  };

  const removeTrainer = (index) => setForm((f) => ({ ...f, trainers: f.trainers.filter((_, i) => i !== index) }));

  // ---------------- Attendees ----------------
  const addAttendeeLocally = (emp) => {
    setAttendees((list) => {
      if (list.some((a) => a.empNo === emp.empNo)) {
        toast.info(`${emp.empNo} – ${emp.name} is already on the attendance list.`);
        return list;
      }
      return [...list, emp];
    });
  };

  const addAttendeeInEditMode = async (empNos) => {
    setAttendanceBusy(true);
    try {
      const res = await api(`/sessions/${id}/attendance`, { method: 'POST', body: { empNos } });
      setSession(res.session);
      return res;
    } catch (err) {
      toast.error(err.message);
      return null;
    } finally {
      setAttendanceBusy(false);
    }
  };

  const chooseEmployeeResult = (emp) => {
    if (isEdit) {
      addAttendeeInEditMode([emp.empNo]).then((res) => {
        if (res) {
          if (res.added > 0) toast.success(`${emp.name} added to the attendance list.`);
          else toast.info(res.skippedDetails?.[0] || 'Employee was not added.');
        }
      });
    } else {
      addAttendeeLocally(emp);
    }
    setEmpQuery('');
    setEmpResults([]);
    setEmpOpen(false);
  };

  const parseEmpNumbers = (text) => Array.from(new Set(
    text.split(/[\s,;]+/).map((s) => s.trim()).filter(Boolean),
  ));

  const addBulk = async () => {
    const tokens = parseEmpNumbers(bulkText);
    if (tokens.length === 0) {
      toast.info('Paste or type at least one 8-digit employee number.');
      return;
    }
    setBulkBusy(true);
    setBulkReport(null);
    try {
      if (isEdit) {
        const res = await addAttendeeInEditMode(tokens);
        if (res) {
          setBulkReport({ added: res.added, messages: res.skippedDetails || [] });
          if (res.added > 0) toast.success(`${pluralize(res.added, 'employee')} added to the attendance list.`);
          if (res.added > 0) setBulkText('');
        }
      } else {
        const invalid = tokens.filter((t) => !/^\d{8}$/.test(t));
        const valid = tokens.filter((t) => /^\d{8}$/.test(t));
        const results = await Promise.allSettled(valid.map((no) => api(`/employees/${no}`)));
        const found = [];
        const messages = invalid.map((t) => `${t} – employee number must be 8 digits`);
        results.forEach((r, i) => {
          if (r.status === 'fulfilled') found.push(r.value);
          else messages.push(`${valid[i]} – not found in the employee master`);
        });
        const existing = new Set(attendees.map((a) => a.empNo));
        const fresh = found.filter((e) => !existing.has(e.empNo));
        const dupes = found.length - fresh.length;
        if (dupes > 0) messages.push(`${dupes} employee(s) already on the list`);
        if (fresh.length > 0) {
          setAttendees((list) => [...list, ...fresh.filter((e) => !list.some((a) => a.empNo === e.empNo))]);
          setBulkText('');
          toast.success(`${pluralize(fresh.length, 'employee')} added to the attendance list.`);
        }
        setBulkReport({ added: fresh.length, messages });
      }
    } catch (err) {
      toast.error(err.message);
    } finally {
      setBulkBusy(false);
    }
  };

  const addWholeDepartment = async () => {
    if (!deptPick) {
      toast.info('Select a department first.');
      return;
    }
    setDeptBusy(true);
    setBulkReport(null);
    try {
      const list = await api(`/employees/by-department?department=${encodeURIComponent(deptPick)}`);
      if (!list || list.length === 0) {
        toast.info(`No active employees found in ${deptPick}.`);
        return;
      }
      const messages = [];
      if (isEdit) {
        const existingNos = new Set((session?.attendees || []).map((a) => a.empNo));
        const existing = list.filter((e) => existingNos.has(e.empNo));
        const fresh = list.filter((e) => !existingNos.has(e.empNo));
        if (existing.length > 0) messages.push(`${existing.length} employee(s) already on the attendance list`);
        if (fresh.length === 0) {
          setBulkReport({ added: 0, messages });
          toast.info(`All active employees of ${deptPick} are already on the attendance list.`);
          return;
        }
        let added = 0;
        for (let i = 0; i < fresh.length; i += 500) {
          const chunk = fresh.slice(i, i + 500).map((e) => e.empNo);
          const res = await api(`/sessions/${id}/attendance`, { method: 'POST', body: { empNos: chunk } });
          setSession(res.session);
          added += res.added;
          if (res.skippedDetails?.length) messages.push(...res.skippedDetails);
        }
        setBulkReport({ added, messages });
        if (added > 0) toast.success(`${pluralize(added, 'employee')} from ${deptPick} added to the attendance list.`);
        else toast.info(`No new employees from ${deptPick} were added.`);
      } else {
        const existingNos = new Set(attendees.map((a) => a.empNo));
        const trainerNos = new Set(form.trainers.map((t) => t.employeeNo).filter(Boolean));
        const trainerNames = new Set(form.trainers.map((t) => (t.name || '').trim().toLowerCase()).filter(Boolean));
        const isTrainer = (e) => trainerNos.has(e.empNo) || trainerNames.has((e.name || '').trim().toLowerCase());
        const trainers = list.filter(isTrainer);
        const existing = list.filter((e) => !isTrainer(e) && existingNos.has(e.empNo));
        const fresh = list.filter((e) => !isTrainer(e) && !existingNos.has(e.empNo));
        if (existing.length > 0) messages.push(`${existing.length} employee(s) already on the attendance list`);
        if (trainers.length > 0) messages.push(`${trainers.length} employee(s) are assigned as trainers and were skipped`);
        if (fresh.length === 0) {
          setBulkReport({ added: 0, messages });
          toast.info(`No new employees from ${deptPick} could be added.`);
          return;
        }
        setAttendees((prev) => {
          const have = new Set(prev.map((a) => a.empNo));
          return [...prev, ...fresh.filter((e) => !have.has(e.empNo))];
        });
        setBulkReport({ added: fresh.length, messages });
        toast.success(`${pluralize(fresh.length, 'employee')} from ${deptPick} added to the attendance list.`);
      }
    } catch (err) {
      toast.error(err.message);
    } finally {
      setDeptBusy(false);
    }
  };

  const confirmRemove = async () => {
    if (!removeTarget) return;
    setRemoveBusy(true);
    try {
      if (isEdit) {
        const updated = await api(`/sessions/${id}/attendance/${removeTarget.attendanceId}`, { method: 'DELETE' });
        setSession(updated);
        toast.success(`${removeTarget.label} removed from the attendance list.`);
      } else {
        setAttendees((list) => list.filter((a) => a.empNo !== removeTarget.empNo));
        toast.success(`${removeTarget.label} removed from the attendance list.`);
      }
      setRemoveTarget(null);
    } catch (err) {
      toast.error(err.message);
    } finally {
      setRemoveBusy(false);
    }
  };

  // ---------------- Validation & submit ----------------
  const validate = () => {
    const e = {};
    if (!form.trainingTypeId) e.trainingTypeId = 'Select a training name.';
    if (isOtherType && !form.customTrainingName.trim()) e.customTrainingName = 'Type the name of the training.';
    if (!form.dateFrom) e.dateFrom = 'Select the From Date.';
    if (!form.dateTo) e.dateTo = 'Select the To Date.';
    if (form.dateFrom && form.dateTo && form.dateTo < form.dateFrom) e.dateTo = "'To Date' cannot be earlier than 'From Date'.";
    if (!DURATIONS.includes(form.duration)) e.duration = 'Select the training duration.';
    if (!form.venue) e.venue = 'Select the venue.';
    if (form.venue === 'Other' && !form.customVenue.trim()) e.customVenue = 'Enter the venue name.';
    if (form.trainers.length === 0) e.trainers = 'Add at least one trainer.';
    setErrors(e);
    if (Object.keys(e).length > 0) {
      formRef.current?.scrollIntoView({ behavior: 'smooth', block: 'start' });
      return false;
    }
    return true;
  };

  const submit = async (ev) => {
    ev.preventDefault();
    if (!validate()) {
      toast.error('Please correct the highlighted fields.');
      return;
    }
    setSaving(true);
    try {
      const payload = {
        trainingTypeId: form.trainingTypeId,
        customTrainingName: isOtherType ? form.customTrainingName.trim() : null,
        dateFrom: form.dateFrom,
        dateTo: form.dateTo,
        duration: form.duration,
        venue: form.venue,
        customVenue: form.venue === 'Other' ? form.customVenue.trim() : null,
        trainers: form.trainers.map((t) => ({ employeeNo: t.employeeNo || null, name: t.name })),
        attendees: isEdit ? undefined : attendees.map((a) => a.empNo),
      };
      const saved = isEdit
        ? await api(`/sessions/${id}`, { method: 'PUT', body: payload })
        : await api('/sessions', { method: 'POST', body: payload });
      toast.success(isEdit ? 'Training session updated.' : `Training session ${saved.sessionCode} created with ${pluralize(saved.totalAttendees, 'attendee')}.`);
      navigate(`/trainings/${saved.id}`);
    } catch (err) {
      setErrors((e) => ({ ...e, form: err.message }));
      toast.error(err.message);
    } finally {
      setSaving(false);
    }
  };

  if (loading) return <PageLoader label={isEdit ? 'Loading training session…' : 'Loading form…'} />;
  if (loadError) {
    return (
      <div className="page">
        <div className="alert alert-danger"><Icon name="alert" size={17} /><span>{loadError}</span></div>
        <Link to="/trainings" className="btn btn-ghost"><Icon name="arrowLeft" size={16} /> Back to sessions</Link>
      </div>
    );
  }

  const attendanceRows = isEdit
    ? (session?.attendees || []).map((a) => ({ ...a, attendanceId: a.id }))
    : attendees.map((a) => ({ ...a, status: null, attendanceId: null }));
  const hours = HOURS[form.duration] || 0;
  const computedTo = form.dateFrom && !form.dateTo ? addDaysISO(form.dateFrom, durationDays(form.duration) - 1) : null;

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <Link to={isEdit ? `/trainings/${id}` : '/trainings'} className="back-link"><Icon name="arrowLeft" size={15} /> {isEdit ? 'Back to session' : 'Back to sessions'}</Link>
          <h2>{isEdit ? `Edit ${session?.sessionCode}` : 'New training session'}</h2>
          <p>{isEdit ? 'Update the schedule, venue or trainers. Attendance can be added or removed below.' : 'Fill in the training details, add trainers and build the attendance list.'}</p>
        </div>
      </div>

      {errors.form && <div className="alert alert-danger"><Icon name="alert" size={17} /><span>{errors.form}</span></div>}

      <form ref={formRef} onSubmit={submit} className="form-layout" noValidate>
        <div className="form-main">
          {/* ---------------- Training details ---------------- */}
          <section className="card form-card">
            <div className="section-head">
              <span className="step-badge">1</span>
              <div>
                <h3>Training details</h3>
                <p>What is being conducted, when, for how long and where.</p>
              </div>
            </div>
            <div className="form-grid">
              <Field label="Training Name" required error={errors.trainingTypeId} className="span-2">
                <select value={form.trainingTypeId} onChange={(e) => setField('trainingTypeId', e.target.value)} aria-label="Training name">
                  <option value="">Select training name…</option>
                  {activeTypes.map((t) => (
                    <option key={t.id} value={t.id}>{t.name}{t.active ? '' : ' (inactive)'}</option>
                  ))}
                </select>
                {selectedType && (
                  <span className="field-hint">
                    {selectedType.other
                      ? 'Other training – type the training name below. It is saved with this session.'
                      : selectedType.recurringReport
                        ? `Recurring programme – refresher training is due every ${frequencyLabel(selectedType.frequencyMonths)} (see Training Frequency below).`
                        : 'One-time programme – no refresher frequency.'}
                  </span>
                )}
              </Field>

              {isOtherType && (
                <Field label="Training name (typed)" required error={errors.customTrainingName} className="span-2"
                  hint="Example: Emergency Response Drill – Mock Exercise">
                  <input type="text" value={form.customTrainingName} maxLength={160}
                    onChange={(e) => setField('customTrainingName', e.target.value)}
                    placeholder="Enter the training name" autoFocus />
                </Field>
              )}

              <Field label="From Date" required error={errors.dateFrom}>
                <input type="date" value={form.dateFrom} onChange={(e) => onDateFromChange(e.target.value)} />
              </Field>
              <Field label="To Date" required error={errors.dateTo}
                hint={computedTo ? `Suggested: ${fmtDate(computedTo)}` : undefined}>
                <input type="date" value={form.dateTo} min={form.dateFrom || undefined} onChange={(e) => onDateToChange(e.target.value)} />
              </Field>

              <Field label="Duration" required error={errors.duration} hint={hours ? `= ${hours} training hour${hours === 1 ? '' : 's'}` : undefined}>
                <select value={form.duration} onChange={(e) => onDurationChange(e.target.value)}>
                  {DURATIONS.map((d) => <option key={d} value={d}>{d} ({HOURS[d]} hr{HOURS[d] === 1 ? '' : 's'})</option>)}
                </select>
              </Field>

              <Field label="Training Frequency" hint="Auto-populated from the selected training name.">
                <input
                  type="text"
                  readOnly
                  className="input-readonly"
                  value={selectedType ? (selectedType.recurringReport ? `Every ${frequencyLabel(selectedType.frequencyMonths)}` : 'Not applicable (one-time programme)') : ''}
                  placeholder="Select a training name"
                  aria-label="Training frequency"
                  title="Training frequency is picked automatically from the training type"
                />
              </Field>

              <Field label="Venue" required error={errors.venue}>
                <select value={form.venue} onChange={(e) => setField('venue', e.target.value)}>
                  <option value="">Select venue…</option>
                  {VENUES.map((v) => <option key={v} value={v}>{v === 'Other' ? 'Other (type venue name)' : v}</option>)}
                </select>
              </Field>
              {form.venue === 'Other' && (
                <Field label="Venue name" required error={errors.customVenue} className="span-2">
                  <input type="text" value={form.customVenue} maxLength={160}
                    onChange={(e) => setField('customVenue', e.target.value)}
                    placeholder="Example: Plant Area – Central Muster Point" autoFocus />
                </Field>
              )}
            </div>
          </section>

          {/* ---------------- Trainers ---------------- */}
          <section className="card form-card">
            <div className="section-head">
              <span className="step-badge">2</span>
              <div>
                <h3>Trainers</h3>
                <p>Search the employee master or type the name of an external / guest faculty. Add one or more trainers.</p>
              </div>
            </div>
            {errors.trainers && <div className="inline-error"><Icon name="alert" size={15} /> {errors.trainers}</div>}

            <div className="trainer-list">
              {form.trainers.map((t, i) => (
                <span key={`${t.employeeNo || t.name}-${i}`} className="trainer-chip">
                  <Icon name={t.employeeNo ? 'user' : 'award'} size={15} />
                  <span>
                    <strong>{t.name}</strong>
                    <em>{t.employeeNo ? `Emp ${t.employeeNo}` : 'Typed trainer'}</em>
                  </span>
                  <button type="button" onClick={() => removeTrainer(i)} aria-label={`Remove ${t.name}`}><Icon name="x" size={14} /></button>
                </span>
              ))}
              {form.trainers.length === 0 && (
                <span className="muted">No trainers added yet.</span>
              )}
            </div>

            <div className="search-add-row">
              <div className="search-box search-box-inline">
                <Icon name="search" size={17} />
                <input
                  type="text"
                  value={trainerQuery}
                  onChange={(e) => { setTrainerQuery(limitEmpSearch(e.target.value)); setTrainerOpen(true); setErrors((er) => ({ ...er, trainers: undefined, trainerQuery: undefined })); }}
                  onFocus={() => setTrainerOpen(true)}
                  onBlur={() => setTimeout(() => setTrainerOpen(false), 160)}
                  onKeyDown={onTrainerKeyDown}
                  inputMode={/^\s*\d/.test(trainerQuery) ? 'numeric' : undefined}
                  placeholder="Search trainer by name or 8-digit employee number, or type a full name…"
                  aria-label="Search or type trainer"
                />
                <button type="button" className="btn btn-ghost btn-sm" onClick={addTypedTrainer}>
                  <Icon name="plus" size={15} /> Add typed name
                </button>
                {trainerOpen && trainerQuery.trim().length >= 2 && (
                  <div className="search-dropdown">
                    {trainerResults.length === 0 ? (
                      <div className="dropdown-empty">No employee matches “{trainerQuery.trim()}”. Use <b>Add typed name</b> to add it as a trainer.</div>
                    ) : trainerResults.map((e) => (
                      <button type="button" key={e.empNo} className="dropdown-item" onMouseDown={(ev) => { ev.preventDefault(); addTrainer({ employeeNo: e.empNo, name: e.name }); }}>
                        <span className="dd-avatar">{e.name.slice(0, 1)}</span>
                        <span className="dd-text"><strong>{e.name}</strong><em>{e.empNo} · {e.designation} · {e.department}</em></span>
                        <Icon name="plus" size={16} />
                      </button>
                    ))}
                  </div>
                )}
              </div>
            </div>
            <p className="helper-note"><Icon name="info" size={14} /> Press <kbd>Enter</kbd> to add the first matching employee, or the typed name when there is no match.</p>
          </section>

          {/* ---------------- Attendance ---------------- */}
          <section className="card form-card">
            <div className="section-head">
              <span className="step-badge">3</span>
              <div>
                <h3>Attendance list</h3>
                <p>Add employees by searching the master or by pasting 8-digit employee numbers. Attendance status is filled automatically from the online assessment.</p>
              </div>
            </div>

            <div className="att-add-grid">
              <div className="search-box search-box-inline">
                <Icon name="search" size={17} />
                <input
                  type="text"
                  value={empQuery}
                  onChange={(e) => { setEmpQuery(limitEmpSearch(e.target.value)); setEmpOpen(true); }}
                  onFocus={() => setEmpOpen(true)}
                  onBlur={() => setTimeout(() => setEmpOpen(false), 160)}
                  inputMode={/^\s*\d/.test(empQuery) ? 'numeric' : undefined}
                  placeholder="Search employee by name or 8-digit employee number…"
                  aria-label="Search employee to add to attendance"
                />
                {empOpen && empQuery.trim().length >= 2 && (
                  <div className="search-dropdown">
                    {empResults.length === 0 ? (
                      <div className="dropdown-empty">No active employee matches “{empQuery.trim()}”.</div>
                    ) : empResults.map((e) => (
                      <button type="button" key={e.empNo} className="dropdown-item" onMouseDown={(ev) => { ev.preventDefault(); chooseEmployeeResult(e); }}>
                        <span className="dd-avatar">{e.name.slice(0, 1)}</span>
                        <span className="dd-text"><strong>{e.name}</strong><em>{e.empNo} · {e.designation} · {e.department}</em></span>
                        <Icon name="plus" size={16} />
                      </button>
                    ))}
                  </div>
                )}
              </div>
              <div className="bulk-box">
                <textarea
                  rows={2}
                  value={bulkText}
                  onChange={(e) => setBulkText(e.target.value)}
                  placeholder="Paste 8-digit employee numbers (e.g. 90000109, 90000110)"
                  aria-label="Bulk add employee numbers"
                />
                <button type="button" className="btn btn-ghost" onClick={addBulk} disabled={bulkBusy || attendanceBusy}>
                  {bulkBusy || attendanceBusy ? 'Adding…' : 'Add numbers'}
                </button>
              </div>
            </div>

            <div className="dept-add-row">
              <label className="inline-select">
                <span>Add whole department</span>
                <select value={deptPick} onChange={(e) => setDeptPick(e.target.value)} aria-label="Select department to add all employees" disabled={deptBusy || attendanceBusy}>
                  <option value="">Select department…</option>
                  {departments.map((d) => <option key={d} value={d}>{d}</option>)}
                </select>
              </label>
              <button type="button" className="btn btn-ghost" onClick={addWholeDepartment} disabled={!deptPick || deptBusy || attendanceBusy}>
                <Icon name="users" size={15} /> {deptBusy ? 'Adding department…' : 'Add all employees of department'}
              </button>
              <span className="field-hint dept-add-hint">Selecting a department adds every active employee of that department to the attendance list.</span>
            </div>

            {bulkReport && (bulkReport.added > 0 || bulkReport.messages.length > 0) && (
              <div className={`alert ${bulkReport.messages.length > 0 ? 'alert-warning' : 'alert-success'} alert-dismissible`}>
                <Icon name={bulkReport.messages.length > 0 ? 'alert' : 'checkCircle'} size={16} />
                <div>
                  <strong>{bulkReport.added} added.</strong>
                  {bulkReport.messages.length > 0 && (
                    <ul className="alert-list">{bulkReport.messages.map((m, i) => <li key={i}>{m}</li>)}</ul>
                  )}
                </div>
                <button type="button" className="alert-close" onClick={() => setBulkReport(null)} aria-label="Dismiss"><Icon name="x" size={14} /></button>
              </div>
            )}

            {attendanceRows.length === 0 ? (
              <EmptyState icon="users" title="No employees on the attendance list yet"
                text="Search above or paste employee numbers. You can also add attendees later from the session page." />
            ) : (
              <div className="table-wrap att-table-wrap">
                <table className="table table-compact">
                  <thead>
                    <tr>
                      <th>#</th>
                      <th>Employee number</th>
                      <th>Employee name</th>
                      <th>Designation</th>
                      <th>Grade</th>
                      <th>Department</th>
                      <th>Section</th>
                      {isEdit && <th>Status</th>}
                      <th></th>
                    </tr>
                  </thead>
                  <tbody>
                    {attendanceRows.map((a, i) => (
                      <tr key={a.empNo}>
                        <td className="muted">{i + 1}</td>
                        <td><code>{a.empNo}</code></td>
                        <td><strong>{a.name}</strong></td>
                        <td>{a.designation}</td>
                        <td>{a.grade}</td>
                        <td>{a.department}</td>
                        <td>{a.section}</td>
                        {isEdit && <td><StatusBadge status={a.status} /></td>}
                        <td className="num">
                          <button type="button" className="icon-btn icon-btn-danger" title="Remove from attendance"
                            aria-label={`Remove ${a.name}`}
                            onClick={() => setRemoveTarget({
                              empNo: a.empNo,
                              attendanceId: a.attendanceId,
                              label: `${a.empNo} – ${a.name}`,
                              hasAttemptOrFeedback: Boolean(a.attemptSubmitted || a.feedbackSubmitted),
                            })}>
                            <Icon name="trash" size={16} />
                          </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
            <p className="helper-note"><Icon name="info" size={14} /> New attendees start as <b>Awaiting assessment</b>. When a participant scores 7/10 or more in the online test they become <b>Present</b>; below 7 they become <b>Absent</b>.</p>
          </section>
        </div>

        {/* ---------------- Side summary ---------------- */}
        <aside className="form-side">
          <div className="card summary-card">
            <div className="summary-top">
              <span className="eyebrow">Training</span>
              <strong>{isOtherType ? (form.customTrainingName.trim() || 'Other training (name pending)') : (selectedType?.name || 'Not selected')}</strong>
            </div>
            <dl className="summary-list">
              <div><dt>From</dt><dd>{form.dateFrom ? fmtDate(form.dateFrom) : '—'}</dd></div>
              <div><dt>To</dt><dd>{form.dateTo ? fmtDate(form.dateTo) : '—'}</dd></div>
              <div><dt>Duration</dt><dd>{form.duration}{hours ? ` · ${hours} hrs` : ''}</dd></div>
              <div><dt>Venue</dt><dd>{form.venue === 'Other' ? (form.customVenue.trim() || 'Other (name pending)') : (form.venue || '—')}</dd></div>
              <div><dt>Trainer(s)</dt><dd>{form.trainers.length === 0 ? 'None yet' : form.trainers.map((t) => t.name).join(', ')}</dd></div>
              <div><dt>Attendees</dt><dd>{isEdit ? session?.totalAttendees ?? 0 : attendees.length}</dd></div>
              {selectedType && (
                <div><dt>Refresher validity</dt><dd>{selectedType.recurringReport ? `Every ${frequencyLabel(selectedType.frequencyMonths)}` : 'Not recurring'}</dd></div>
              )}
            </dl>

            {selectedType && !isOtherType && (
              selectedType.questionCount >= 10 ? (
                <div className="summary-note summary-note-ok">
                  <Icon name="checkCircle" size={16} />
                  <span><strong>Assessment ready.</strong> {selectedType.questionCount} active questions in the bank. Participants will get 10 random questions.</span>
                </div>
              ) : (
                <div className="summary-note summary-note-warn">
                  <Icon name="alert" size={16} />
                  <span><strong>Question bank: {selectedType.questionCount} of 10.</strong> Add {10 - selectedType.questionCount} more question(s) under Question Bank before participants can take the test.</span>
                </div>
              )
            )}

            <div className="summary-actions">
              <button type="submit" className="btn btn-primary btn-block btn-lg" disabled={saving}>
                {saving ? 'Saving…' : isEdit ? 'Save changes' : 'Create training session'}
                {!saving && <Icon name="check" size={17} />}
              </button>
              <Link to={isEdit ? `/trainings/${id}` : '/trainings'} className="btn btn-ghost btn-block">Cancel</Link>
            </div>
          </div>
          {isEdit && (
            <div className="card tip-card">
              <p>The training name cannot be changed once any participant has started the online assessment. Dates, duration, venue and trainers can be edited at any time.</p>
            </div>
          )}
        </aside>
      </form>

      {removeTarget && (
        <ConfirmDialog
          title="Remove from attendance list?"
          message={removeTarget.hasAttemptOrFeedback
            ? `${removeTarget.label} has already attempted the assessment or given feedback. Removing them will also delete their attempt and feedback. The action can be reversed from the Audit section if needed.`
            : `Remove ${removeTarget.label} from this training session's attendance list?`}
          confirmLabel="Remove attendee"
          danger
          busy={removeBusy}
          onConfirm={confirmRemove}
          onClose={() => setRemoveTarget(null)}
        />
      )}
    </div>
  );
}
