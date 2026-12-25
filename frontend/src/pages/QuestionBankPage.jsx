import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { api, downloadFile, uploadFile } from '../api.js';
import Icon from '../components/Icons.jsx';
import Modal, { ConfirmDialog } from '../components/Modal.jsx';
import { useToast } from '../components/Toast.jsx';
import { EmptyState, Field, PageLoader } from '../components/Ui.jsx';

const LETTERS = ['A', 'B', 'C', 'D'];
const emptyQuestion = { trainingTypeId: '', questionText: '', optionA: '', optionB: '', optionC: '', optionD: '', correctOption: 'A' };

function QuestionModal({ initial, types, defaultTypeId, onClose, onSaved }) {
  const toast = useToast();
  const isEdit = Boolean(initial?.id);
  const [form, setForm] = useState(() => (initial ? {
    trainingTypeId: initial.trainingTypeId,
    questionText: initial.questionText,
    optionA: initial.optionA,
    optionB: initial.optionB,
    optionC: initial.optionC,
    optionD: initial.optionD,
    correctOption: initial.correctOption,
  } : { ...emptyQuestion, trainingTypeId: defaultTypeId }));
  const [errors, setErrors] = useState({});
  const [saving, setSaving] = useState(false);

  const set = (name, value) => {
    setForm((f) => ({ ...f, [name]: value }));
    setErrors((e) => ({ ...e, [name]: undefined, form: undefined }));
  };

  const submit = async () => {
    const e = {};
    if (!form.trainingTypeId) e.trainingTypeId = 'Select the training name.';
    if (!form.questionText.trim()) e.questionText = 'Question text is required.';
    LETTERS.forEach((l) => {
      if (!form[`option${l}`].trim()) e[`option${l}`] = `Option ${l} is required.`;
    });
    if (!LETTERS.includes(form.correctOption)) e.correctOption = 'Select the correct option.';
    setErrors(e);
    if (Object.keys(e).length > 0) return;
    setSaving(true);
    try {
      const payload = {
        trainingTypeId: form.trainingTypeId,
        questionText: form.questionText.trim(),
        optionA: form.optionA.trim(),
        optionB: form.optionB.trim(),
        optionC: form.optionC.trim(),
        optionD: form.optionD.trim(),
        correctOption: form.correctOption,
      };
      const saved = isEdit
        ? await api(`/questions/${initial.id}`, { method: 'PUT', body: payload })
        : await api('/questions', { method: 'POST', body: payload });
      toast.success(isEdit ? (initial?.active === false ? 'Question updated and restored to the active bank.' : 'Question updated.') : 'Question added to the bank.');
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
      title={isEdit ? 'Edit question' : 'Add question'}
      subtitle="Multiple choice question with four options (A–D) and one correct answer."
      onClose={saving ? () => {} : onClose}
      size="lg"
      footer={(
        <>
          <button type="button" className="btn btn-ghost" onClick={onClose} disabled={saving}>Cancel</button>
          <button type="button" className="btn btn-primary" onClick={submit} disabled={saving}>
            {saving ? 'Saving…' : isEdit ? 'Save changes' : 'Add question'}
          </button>
        </>
      )}
    >
      <div className="form-stack">
        {errors.form && <div className="alert alert-danger"><Icon name="alert" size={16} /><span>{errors.form}</span></div>}
        <Field label="Training name" required error={errors.trainingTypeId}>
          <select value={form.trainingTypeId} onChange={(e) => set('trainingTypeId', e.target.value)}>
            <option value="">Select training name…</option>
            {types.map((t) => <option key={t.id} value={t.id}>{t.name}</option>)}
          </select>
        </Field>
        <Field label="Question" required error={errors.questionText}>
          <textarea rows={3} maxLength={1000} value={form.questionText} onChange={(e) => set('questionText', e.target.value)}
            placeholder="Type the question as it should appear to the participant…" />
        </Field>
        <div className="option-grid">
          {LETTERS.map((l) => (
            <Field key={l} label={`Option ${l}`} required error={errors[`option${l}`]}>
              <div className="option-input-row">
                <span className={`option-letter ${form.correctOption === l ? 'correct' : ''}`}>{l}</span>
                <input type="text" maxLength={500} value={form[`option${l}`]} onChange={(e) => set(`option${l}`, e.target.value)}
                  placeholder={`Option ${l}`} />
              </div>
            </Field>
          ))}
        </div>
        <Field label="Correct option" required error={errors.correctOption} hint="Participants score one mark for each correct answer. 10 questions are picked at random; 7 or more marks are needed to be marked Present.">
          <div className="correct-picker" role="radiogroup" aria-label="Correct option">
            {LETTERS.map((l) => (
              <button key={l} type="button" role="radio" aria-checked={form.correctOption === l}
                className={`correct-choice ${form.correctOption === l ? 'active' : ''}`}
                onClick={() => set('correctOption', l)}>
                <span className="option-letter">{l}</span>
                <span className="correct-choice-text">{form[`option${l}`].trim() || `Option ${l}`}</span>
                {form.correctOption === l && <Icon name="checkCircle" size={17} />}
              </button>
            ))}
          </div>
        </Field>
      </div>
    </Modal>
  );
}

export default function QuestionBankPage() {
  const toast = useToast();
  const [params, setParams] = useSearchParams();
  const [types, setTypes] = useState(null);
  const [questions, setQuestions] = useState(null);
  const [loadingQuestions, setLoadingQuestions] = useState(false);
  const [query, setQuery] = useState('');
  const [modal, setModal] = useState(null);       // null | {mode:'add'} | {mode:'edit', question}
  const [deleteTarget, setDeleteTarget] = useState(null);
  const [deleting, setDeleting] = useState(false);
  const [importing, setImporting] = useState(false);
  const [importReport, setImportReport] = useState(null);
  const fileRef = useRef(null);
  const [loadError, setLoadError] = useState('');

  const selectedTypeId = params.get('type') || '';

  const loadTypes = useCallback(async () => {
    const list = await api('/training-types');
    setTypes(list);
    return list;
  }, []);

  useEffect(() => {
    loadTypes()
      .then((list) => {
        if (!params.get('type') && list.length > 0) {
          const preferred = list.find((t) => t.questionCount >= 10) || list.find((t) => !t.other) || list[0];
          setParams({ type: preferred.id }, { replace: true });
        }
      })
      .catch((err) => setLoadError(err.message));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const loadQuestions = useCallback(async (typeId) => {
    if (!typeId) return;
    setLoadingQuestions(true);
    try {
      const list = await api(`/questions?trainingTypeId=${encodeURIComponent(typeId)}`);
      setQuestions(list);
    } catch (err) {
      toast.error(err.message);
      setQuestions([]);
    } finally {
      setLoadingQuestions(false);
    }
  }, [toast]);

  useEffect(() => {
    setImportReport(null);
    if (selectedTypeId) loadQuestions(selectedTypeId);
  }, [selectedTypeId, loadQuestions]);

  const selectedType = useMemo(() => (types || []).find((t) => t.id === selectedTypeId) || null, [types, selectedTypeId]);
  const activeQuestions = useMemo(() => (questions || []).filter((q) => q.active), [questions]);
  const inactiveQuestions = useMemo(() => (questions || []).filter((q) => !q.active), [questions]);

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    const match = (item) => !q || [item.questionText, item.optionA, item.optionB, item.optionC, item.optionD].join(' ').toLowerCase().includes(q);
    return { active: activeQuestions.filter(match), inactive: inactiveQuestions.filter(match) };
  }, [activeQuestions, inactiveQuestions, query]);

  const refresh = async () => {
    await loadTypes();
    await loadQuestions(selectedTypeId);
  };

  const onSaved = async (saved) => {
    setModal(null);
    if (saved.trainingTypeId !== selectedTypeId) {
      setParams({ type: saved.trainingTypeId });
    } else {
      await refresh();
    }
    if (!saved.active && saved.trainingTypeId === selectedTypeId) await refresh();
  };

  const doDelete = async () => {
    if (!deleteTarget) return;
    setDeleting(true);
    try {
      await api(`/questions/${deleteTarget.id}`, { method: 'DELETE' });
      toast.success('Question removed from the active bank. Past attempts are not affected.');
      setDeleteTarget(null);
      await refresh();
    } catch (err) {
      toast.error(err.message);
    } finally {
      setDeleting(false);
    }
  };

  const importCsv = async (file) => {
    if (!file) return;
    if (!selectedTypeId) { toast.error('Select a training name first.'); return; }
    if (!file.name.toLowerCase().endsWith('.csv')) {
      toast.error('Only .csv files are supported. Use the template to prepare the file.');
      return;
    }
    setImporting(true);
    setImportReport(null);
    try {
      const res = await uploadFile(`/questions/import?trainingTypeId=${encodeURIComponent(selectedTypeId)}`, file);
      setImportReport(res);
      if (res.imported > 0) toast.success(`${res.imported} question(s) imported.`);
      else toast.info('No questions were imported. Check the errors listed.');
      await refresh();
    } catch (err) {
      toast.error(err.message);
    } finally {
      setImporting(false);
      if (fileRef.current) fileRef.current.value = '';
    }
  };

  if (loadError) return <div className="alert alert-danger"><Icon name="alert" size={17} /><span>{loadError}</span></div>;
  if (!types) return <PageLoader label="Loading question bank…" />;

  const required = 10;
  const activeCount = activeQuestions.length;
  const remaining = Math.max(0, required - activeCount);

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <h2>Question bank</h2>
          <p>Manage multiple-choice questions for each training programme. Participants get <b>10 random questions</b> from the active bank and need <b>7 correct answers</b> to be marked Present.</p>
        </div>
        <div className="page-actions">
          <button type="button" className="btn btn-ghost" onClick={() => downloadFile('/questions/template').then((f) => toast.success(`Downloaded ${f}`)).catch((e) => toast.error(e.message))}>
            <Icon name="file" size={16} /> CSV template
          </button>
          <button type="button" className="btn btn-ghost" onClick={() => fileRef.current?.click()} disabled={importing}>
            <Icon name="upload" size={16} /> {importing ? 'Importing…' : 'Import CSV'}
          </button>
          <input ref={fileRef} type="file" accept=".csv,text/csv" hidden onChange={(e) => importCsv(e.target.files?.[0])} />
          <button type="button" className="btn btn-primary" onClick={() => setModal({ mode: 'add' })} disabled={!selectedTypeId}>
            <Icon name="plus" size={17} /> Add question
          </button>
        </div>
      </div>

      <div className="toolbar card bank-toolbar">
        <label className="bank-select">
          <span className="field-label">Training programme</span>
          <select value={selectedTypeId} onChange={(e) => setParams({ type: e.target.value })} aria-label="Select training programme">
            {[['bank', 'Programmes with a question bank'], ['other', 'Other programmes']].map(([group, label]) => {
              const list = types.filter((t) => (group === 'bank' ? t.questionCount > 0 || t.other : t.questionCount === 0 && !t.other));
              if (list.length === 0) return null;
              return (
                <optgroup key={group} label={label}>
                  {list.map((t) => (
                    <option key={t.id} value={t.id}>{t.name} — {t.questionCount} question{t.questionCount === 1 ? '' : 's'}</option>
                  ))}
                </optgroup>
              );
            })}
          </select>
        </label>
        <div className="search-box">
          <Icon name="search" size={17} />
          <input type="search" placeholder="Search within this bank…" value={query} onChange={(e) => setQuery(e.target.value)} aria-label="Search questions" />
        </div>
        <div className="bank-status">
          {selectedType && (
            remaining === 0 ? (
              <span className="pill pill-green"><Icon name="checkCircle" size={14} /> Assessment ready · {activeCount} active</span>
            ) : (
              <span className="pill pill-amber"><Icon name="alert" size={14} /> {activeCount} of {required} active · add {remaining} more</span>
            )
          )}
        </div>
      </div>

      {importReport && (
        <div className={`alert ${importReport.errors?.length ? 'alert-warning' : 'alert-success'} alert-dismissible`}>
          <Icon name={importReport.errors?.length ? 'alert' : 'checkCircle'} size={17} />
          <div>
            <strong>{importReport.imported} question(s) imported.</strong>
            {importReport.errors?.length > 0 && (
              <>
                <div>{importReport.errors.length} row(s) were skipped:</div>
                <ul className="alert-list">{importReport.errors.slice(0, 12).map((m, i) => <li key={i}>{m}</li>)}</ul>
              </>
            )}
          </div>
          <button type="button" className="alert-close" onClick={() => setImportReport(null)} aria-label="Dismiss"><Icon name="x" size={15} /></button>
        </div>
      )}

      {selectedType?.other && activeCount === 0 && (
        <div className="alert alert-info">
          <Icon name="info" size={17} />
          <span>Sessions created with the training name <b>“Other training”</b> use this bank. Add at least 10 questions here if you want to run the online assessment for custom-named trainings.</span>
        </div>
      )}

      {loadingQuestions || questions === null ? (
        <PageLoader label="Loading questions…" />
      ) : questions.length === 0 ? (
        <div className="card">
          <EmptyState icon="book" title="No questions in this bank yet"
            text={`Add at least ${required} active questions so participants can take the 10-question assessment for “${selectedType?.name || ''}”. You can add them one by one or import a CSV file.`}
            action={<div className="btn-row"><button type="button" className="btn btn-primary" onClick={() => setModal({ mode: 'add' })}><Icon name="plus" size={16} /> Add first question</button><button type="button" className="btn btn-ghost" onClick={() => fileRef.current?.click()}><Icon name="upload" size={16} /> Import CSV</button></div>} />
        </div>
      ) : (
        <>
          {filtered.active.length === 0 && query && (
            <div className="card"><EmptyState icon="search" title="No active questions match your search" text="Try a different search term." /></div>
          )}
          <div className="question-list">
            {filtered.active.map((q, i) => (
              <article key={q.id} className="question-card">
                <div className="question-head">
                  <div className="question-number">Q{activeQuestions.indexOf(q) + 1}</div>
                  <div className="question-text">{q.questionText}</div>
                  <div className="question-actions">
                    <button type="button" className="icon-btn" title="Edit question" aria-label="Edit question" onClick={() => setModal({ mode: 'edit', question: q })}><Icon name="edit" size={16} /></button>
                    <button type="button" className="icon-btn icon-btn-danger" title="Remove question" aria-label="Remove question" onClick={() => setDeleteTarget(q)}><Icon name="trash" size={16} /></button>
                  </div>
                </div>
                <div className="option-list">
                  {LETTERS.map((l) => {
                    const text = q[`option${l}`];
                    const correct = q.correctOption === l;
                    return (
                      <div key={l} className={`option-row ${correct ? 'correct' : ''}`}>
                        <span className="option-letter">{l}</span>
                        <span className="option-text">{text}</span>
                        {correct && <span className="correct-tag"><Icon name="check" size={13} /> Correct answer</span>}
                      </div>
                    );
                  })}
                </div>
              </article>
            ))}
          </div>

          {inactiveQuestions.length > 0 && (
            <section className="inactive-bank">
              <h4><Icon name="info" size={16} /> Removed questions ({inactiveQuestions.length})</h4>
              <p className="muted">Removed questions are not shown to participants, but they stay in the database so past assessment attempts remain valid.</p>
              <div className="card table-card">
                <div className="table-wrap">
                  <table className="table table-compact">
                    <thead><tr><th>Question</th><th>Correct answer</th><th></th></tr></thead>
                    <tbody>
                      {filtered.inactive.map((q) => (
                        <tr key={q.id}>
                          <td>{q.questionText}</td>
                          <td>{q.correctOption} – {q[`option${q.correctOption}`]}</td>
                          <td className="num">
                            <button type="button" className="btn btn-ghost btn-sm" onClick={() => setModal({ mode: 'edit', question: q })}>
                              <Icon name="edit" size={14} /> Edit / restore
                            </button>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </div>
            </section>
          )}
        </>
      )}

      <div className="bank-help card">
        <div className="bank-help-icon"><Icon name="info" size={20} /></div>
        <div>
          <strong>How the online assessment works</strong>
          <p>Each participant opens the link shared by the F&amp;S officer and enters their 8-digit employee number. They get <b>10 questions picked at random</b> from the active bank of the session's training programme, with <b>one attempt only</b>.
            Scoring <b>7 or more out of 10</b> marks their attendance <b>Present</b>; a lower score marks them <b>Absent</b>. The officer can reset a single attempt from the session page if a participant could not complete the test.</p>
          <p className="muted">CSV import format: <code>question,optionA,optionB,optionC,optionD,correctOption</code> (correctOption = A, B, C or D). <Link to="/training-types">Manage training programmes</Link> or go back to <Link to="/trainings">Training Sessions</Link>.</p>
        </div>
      </div>

      {modal?.mode === 'add' && (
        <QuestionModal types={types} defaultTypeId={selectedTypeId} onClose={() => setModal(null)} onSaved={onSaved} />
      )}
      {modal?.mode === 'edit' && (
        <QuestionModal initial={modal.question} types={types} defaultTypeId={selectedTypeId} onClose={() => setModal(null)} onSaved={onSaved} />
      )}
      {deleteTarget && (
        <ConfirmDialog
          title="Remove this question?"
          message={`“${deleteTarget.questionText}” will be removed from the active bank so it is no longer served to participants. Past attempts that already used it are not affected.`}
          confirmLabel="Remove question"
          danger
          busy={deleting}
          onConfirm={doDelete}
          onClose={() => setDeleteTarget(null)}
        />
      )}
    </div>
  );
}
