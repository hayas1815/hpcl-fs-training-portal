import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { api } from '../api.js';
import Icon from '../components/Icons.jsx';
import hpclLogo from '../assets/hpcl-official-logo.jpg';
import { ConfirmDialog } from '../components/Modal.jsx';
import { StarInput } from '../components/Ui.jsx';
import { fmtDate, initials } from '../format.js';

const LETTERS = ['A', 'B', 'C', 'D'];

function ParticipantTopbar() {
  return (
    <header className="p-topbar hpcl-topbar">
      <div className="p-topbar-inner">
        <div className="p-brand hpcl-brand">
          <img className="p-brand-logo hpcl-logo" src={hpclLogo} alt="HPCL" />
          <span className="office-brand-sep" aria-hidden="true" />
          <div><b>Hindustan Petroleum Corporation Limited</b><span>(A Maharatna Company)</span></div>
        </div>
        <strong className="p-topbar-title">Fire &amp; Safety Training &middot; Participant Assessment</strong>
        <button type="button" className="p-close-button" onClick={() => {
          window.close();
          setTimeout(() => { if (!window.closed) window.location.assign('/login'); }, 100);
        }} aria-label="Close participant page">
          <Icon name="x" size={16} /> Close
        </button>
      </div>
    </header>
  );
}

function ParticipantFooter() {
  return (
    <footer className="p-footer">
      HPCL Fire &amp; Safety Training Management Portal &middot; Participant assessment &amp; feedback
    </footer>
  );
}

function StarsDisplay({ value, size = 16 }) {
  const n = Math.round(Number(value) || 0);
  return (
    <span className="stars-display" aria-label={`${value} out of 5`}>
      {[1, 2, 3, 4, 5].map((i) => (
        <Icon key={i} name="star" size={size} filled={i <= n} strokeWidth={1.6} className={i <= n ? 'star-on' : 'star-off'} />
      ))}
    </span>
  );
}

function StatusBanner({ state }) {
  if (!state) return null;
  if (state.attemptSubmitted) {
    const passed = state.attendanceStatus === 'PRESENT';
    return (
      <div className={`status-banner ${passed ? 'status-pass' : 'status-fail'}`}>
        <div className="status-banner-icon"><Icon name={passed ? 'award' : 'alert'} size={26} /></div>
        <div>
          <strong>{passed ? 'Assessment passed – you are marked Present' : 'Score below 7/10 – marked Absent'}</strong>
          <span>{state.score} / {state.totalQuestions} correct · {passed ? 'Attendance: Present' : 'Attendance: Absent'}</span>
        </div>
      </div>
    );
  }
  return (
    <div className="status-banner status-wait">
      <div className="status-banner-icon"><Icon name="clock" size={24} /></div>
      <div>
        <strong>Attendance: Awaiting assessment</strong>
        <span>{state.message}</span>
      </div>
    </div>
  );
}

export default function ParticipantPage() {
  const { token } = useParams();
  const [session, setSession] = useState(null);
  const [loadError, setLoadError] = useState('');
  const [loading, setLoading] = useState(true);

  const [empNo, setEmpNo] = useState('');
  const [verifyError, setVerifyError] = useState('');
  const [verifying, setVerifying] = useState(false);
  const [state, setState] = useState(null);

  const [step, setStep] = useState('verify');     // verify | start | quiz | result | feedback | thanks
  const [starting, setStarting] = useState(false);
  const [startError, setStartError] = useState('');
  const [quiz, setQuiz] = useState(null);         // AssessmentStartDto
  const [answers, setAnswers] = useState([]);
  const [current, setCurrent] = useState(0);
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState('');
  const [confirmSubmit, setConfirmSubmit] = useState(false);
  const [result, setResult] = useState(null);

  const [feedback, setFeedback] = useState({ trainerRating: 0, contentRating: 0, durationRating: 0, facilityRating: 0, remarks: '' });
  const [feedbackErrors, setFeedbackErrors] = useState({});
  const [feedbackBusy, setFeedbackBusy] = useState(false);
  const [feedbackDone, setFeedbackDone] = useState(false);
  const quizTopRef = useRef(null);

  useEffect(() => {
    let alive = true;
    setLoading(true);
    api(`/public/sessions/${encodeURIComponent(token)}`, { auth: false })
      .then((data) => { if (alive) setSession(data); })
      .catch((err) => { if (alive) setLoadError(err.message); })
      .finally(() => { if (alive) setLoading(false); });
    return () => { alive = false; };
  }, [token]);

  const applyState = useCallback((next, { preferResult = true } = {}) => {
    setState(next);
    if (next.attemptSubmitted) {
      setResult(next.result || null);
      if (next.retakeAvailable && !next.result?.passed) setStep('result');
      else if (!next.feedbackSubmitted && preferResult) setStep('result');
      else if (next.feedbackSubmitted) setStep('thanks');
      else setStep('feedback');
    } else {
      setStep(next.attemptInProgress ? 'start' : 'start');
    }
  }, []);

  const verify = async (e, overrideEmpNo) => {
    if (e) e.preventDefault();
    const no = (overrideEmpNo ?? empNo).trim();
    setVerifyError('');
    if (!/^\d{8}$/.test(no)) {
      setVerifyError('Enter your 8-digit employee number (numbers only). Example: 90000109.');
      return;
    }
    setVerifying(true);
    try {
      const next = await api(`/public/sessions/${encodeURIComponent(token)}/verify`, { method: 'POST', body: { empNo: no }, auth: false });
      setEmpNo(no);
      applyState(next);
      if (next.feedbackSubmitted) setFeedbackDone(true);
    } catch (err) {
      setVerifyError(err.message);
    } finally {
      setVerifying(false);
    }
  };

  const refreshState = useCallback(async (no, options) => {
    const next = await api(`/public/sessions/${encodeURIComponent(token)}/verify`, { method: 'POST', body: { empNo: no }, auth: false });
    applyState(next, options);
    return next;
  }, [token, applyState]);

  const start = async () => {
    setStartError('');
    setStarting(true);
    try {
      const data = await api(`/public/sessions/${encodeURIComponent(token)}/assessment/start`, { method: 'POST', body: { empNo: state.empNo }, auth: false });
      setQuiz(data);
      setAnswers(new Array(data.totalQuestions).fill(''));
      setCurrent(0);
      setSubmitError('');
      setStep('quiz');
      setTimeout(() => quizTopRef.current?.scrollIntoView({ behavior: 'smooth', block: 'start' }), 30);
    } catch (err) {
      setStartError(err.message);
      // If the attempt is already submitted, refresh to show the result.
      if (err.status === 409) {
        try { await refreshState(state.empNo); } catch { /* keep current view */ }
      }
    } finally {
      setStarting(false);
    }
  };

  const resume = async () => {
    // Starting again returns the same saved set of 10 questions (no new random draw).
    await start();
  };

  const choose = (letter) => {
    setAnswers((list) => {
      const next = [...list];
      next[current] = letter;
      return next;
    });
  };

  const answeredCount = useMemo(() => answers.filter(Boolean).length, [answers]);
  const unanswered = useMemo(() => answers.map((a, i) => (a ? null : i + 1)).filter(Boolean), [answers]);

  const requestSubmit = () => {
    if (answeredCount < (quiz?.totalQuestions || 10)) {
      setSubmitError(`Please answer all questions before submitting. Unanswered: Q${unanswered.join(', Q')}.`);
      // jump to the first unanswered question
      const first = answers.findIndex((a) => !a);
      if (first >= 0) setCurrent(first);
      return;
    }
    setSubmitError('');
    setConfirmSubmit(true);
  };

  const doSubmit = async () => {
    setConfirmSubmit(false);
    setSubmitting(true);
    setSubmitError('');
    try {
      const res = await api(`/public/sessions/${encodeURIComponent(token)}/assessment/submit`, {
        method: 'POST',
        body: { empNo: state.empNo, answers },
        auth: false,
      });
      setResult(res);
      const nextState = await api(`/public/sessions/${encodeURIComponent(token)}/verify`, { method: 'POST', body: { empNo: state.empNo }, auth: false });
      setState(nextState);
      setStep('result');
      setTimeout(() => quizTopRef.current?.scrollIntoView({ behavior: 'smooth', block: 'start' }), 30);
    } catch (err) {
      setSubmitError(err.message);
      if (err.status === 409) {
        try {
          const nextState = await refreshState(state.empNo);
          if (nextState.attemptSubmitted) setStep('result');
        } catch { /* keep error visible */ }
      }
    } finally {
      setSubmitting(false);
    }
  };

  const submitFeedback = async () => {
    const errs = {};
    if (!feedback.trainerRating) errs.trainerRating = 'Rate the trainer.';
    if (!feedback.contentRating) errs.contentRating = 'Rate the training content.';
    if (!feedback.durationRating) errs.durationRating = 'Rate the training duration.';
    if (!feedback.facilityRating) errs.facilityRating = 'Rate the training facility.';
    setFeedbackErrors(errs);
    if (Object.keys(errs).length > 0) return;
    setFeedbackBusy(true);
    try {
      await api(`/public/sessions/${encodeURIComponent(token)}/feedback`, {
        method: 'POST',
        body: {
          empNo: state.empNo,
          trainerRating: feedback.trainerRating,
          contentRating: feedback.contentRating,
          durationRating: feedback.durationRating,
          facilityRating: feedback.facilityRating,
          remarks: feedback.remarks.trim(),
        },
        auth: false,
      });
      setFeedbackDone(true);
      setStep('thanks');
      try {
        const nextState = await api(`/public/sessions/${encodeURIComponent(token)}/verify`, { method: 'POST', body: { empNo: state.empNo }, auth: false });
        setState(nextState);
      } catch { /* non-critical */ }
      setTimeout(() => quizTopRef.current?.scrollIntoView({ behavior: 'smooth', block: 'start' }), 30);
    } catch (err) {
      const message = err.message || 'Could not submit feedback.';
      setFeedbackErrors({ form: message });
      if (err.status === 409) setFeedbackDone(true);
    } finally {
      setFeedbackBusy(false);
    }
  };

  const resetParticipant = () => {
    setState(null);
    setResult(null);
    setQuiz(null);
    setAnswers([]);
    setEmpNo('');
    setVerifyError('');
    setStartError('');
    setSubmitError('');
    setFeedback({ trainerRating: 0, contentRating: 0, durationRating: 0, facilityRating: 0, remarks: '' });
    setFeedbackErrors({});
    setFeedbackDone(false);
    setStep('verify');
  };

  if (loading) {
    return (
      <div className="participant-page">
        <ParticipantTopbar />
        <div className="participant-center p-flex">
          <div className="p-loader"><span className="spinner spinner-lg" /><p>Loading the participant page…</p></div>
        </div>
        <ParticipantFooter />
      </div>
    );
  }

  if (loadError || !session) {
    return (
      <div className="participant-page">
        <ParticipantTopbar />
        <div className="participant-center p-flex">
          <div className="participant-card p-invalid">
            <div className="p-error-icon"><Icon name="alert" size={26} /></div>
            <h2>Participant link not available</h2>
            <p>{loadError || 'This participant link is not valid.'}</p>
            <p className="muted">Please check the link shared by the F&amp;S officer or contact the Fire &amp; Safety department.</p>
            <Link to="/login" className="btn btn-ghost"><Icon name="lock" size={14} /> F&amp;S Officer sign in</Link>
          </div>
        </div>
        <ParticipantFooter />
      </div>
    );
  }

  const bankBlocked = !session.assessmentReady;
  const windowClosed = !session.assessmentOpen;
  const firstUnanswered = answers.findIndex((a) => !a);
  const question = quiz?.questions?.[current];

  return (
    <div className="participant-page">
      <ParticipantTopbar />

      <main className="p-main participant-main-centered" ref={quizTopRef}>
        <section className="participant-card p-session-card">
          <div className="p-session-head">
            <span className="eyebrow">Training session</span>
            <h1>{session.trainingName}</h1>
            <div className="p-session-meta">
              <span><Icon name="calendar" size={15} /> {fmtDate(session.dateFrom)}{session.dateTo !== session.dateFrom ? ` – ${fmtDate(session.dateTo)}` : ''}</span>
              <span><Icon name="clock" size={15} /> {session.duration} · {session.trainingHours} hrs</span>
              <span><Icon name="mapPin" size={15} /> {session.venue}</span>
            </div>
            {session.trainers?.length > 0 && (
              <p className="p-trainers"><Icon name="award" size={15} /> Trainer(s): {session.trainers.map((t) => t.name).join(', ')}</p>
            )}
          </div>
          <div className="p-rules">
            <div><span className="p-rule-icon"><Icon name="book" size={17} /></span><div><strong>10 questions</strong><em>Picked at random from the question bank</em></div></div>
            <div><span className="p-rule-icon"><Icon name="checkCircle" size={17} /></span><div><strong>7 / 10 to pass</strong><em>Score 7 or more to be marked Present</em></div></div>
            <div><span className="p-rule-icon"><Icon name="lock" size={17} /></span><div><strong>One attempt</strong><em>Submit all answers together</em></div></div>
          </div>
        </section>

        {/* ---------------- Step: verify ---------------- */}
        {!state && (
          <section className="participant-card">
            <div className="p-step-head">
              <span className="step-badge">1</span>
              <div>
                <h2>Verify your employee number</h2>
                <p>Enter your 8-digit HPCL employee number. Your name, grade, designation, department and section are filled automatically from the attendance list.</p>
              </div>
            </div>
            {bankBlocked && (
              <div className="alert alert-warning"><Icon name="alert" size={17} /><span>The question bank for this training is not ready yet (fewer than 10 active questions). You can still verify your attendance and submit feedback.</span></div>
            )}
            <form className="p-verify-form" onSubmit={verify} noValidate>
              <label className="field">
                <span className="field-label">Employee number</span>
                <div className="input-icon input-icon-lg">
                  <Icon name="user" size={18} />
                  <input
                    type="text"
                    inputMode="numeric"
                    autoComplete="off"
                    maxLength={8}
                    value={empNo}
                    onChange={(e) => { setEmpNo(e.target.value.replace(/\D/g, '').slice(0, 8)); setVerifyError(''); }}
                    placeholder="8-digit employee number, e.g. 90000109"
                    aria-label="Employee number"
                    autoFocus
                  />
                </div>
              </label>
              {verifyError && <div className="alert alert-danger"><Icon name="alert" size={16} /><span>{verifyError}</span></div>}
              <button type="submit" className="btn btn-primary btn-lg" disabled={verifying}>
                {verifying ? 'Verifying…' : 'Verify & continue'} {!verifying && <Icon name="arrowRight" size={17} />}
              </button>
            </form>
            <p className="p-help"><Icon name="info" size={14} /> Your employee number must be on the attendance list of this session. If it is not, contact the F&amp;S officer.</p>
          </section>
        )}

        {/* ---------------- Verified header ---------------- */}
        {state && (
          <section className="participant-card p-identity-card">
            <div className="p-identity">
              <div className="avatar avatar-lg">{initials(state.name)}</div>
              <div className="p-identity-main">
                <span className="eyebrow">Verified participant</span>
                <h2>{state.name}</h2>
                <div className="p-identity-tags">
                  <span><Icon name="user" size={13} /> {state.empNo}</span>
                  <span><Icon name="award" size={13} /> {state.designation} · {state.grade}</span>
                  <span><Icon name="building" size={13} /> {state.department} · {state.section}</span>
                  <span><Icon name="mail" size={13} /> {state.email}</span>
                </div>
              </div>
              <button type="button" className="btn btn-ghost btn-sm p-switch" onClick={resetParticipant}><Icon name="refresh" size={14} /> Not you?</button>
            </div>
            <StatusBanner state={state} />
          </section>
        )}

        {/* ---------------- Step: start assessment ---------------- */}
        {state && step === 'start' && (!state.attemptSubmitted || state.retakeAvailable) && (
          <section className="participant-card">
            <div className="p-step-head">
              <span className="step-badge">2</span>
              <div>
                <h2>{state.attemptInProgress ? 'Continue your assessment' : state.retakeAvailable ? 'Start a fresh retake assessment' : 'Start the online assessment'}</h2>
                <p>{state.retakeAvailable ? 'A new set of 10 questions is prepared for this retake.' : 'Ten multiple-choice questions'} for <b>{session.trainingName}</b>. Read each question and choose the one correct option (A–D).</p>
              </div>
            </div>

            {state.attemptInProgress && (
              <div className="alert alert-info"><Icon name="info" size={17} /><span>You already started this assessment. Continue to resume the same set of 10 questions and submit your answers.</span></div>
            )}
            {bankBlocked && (
              <div className="alert alert-warning"><Icon name="alert" size={17} /><span>The question bank for this training does not have 10 active questions yet, so the assessment cannot start. You can still give feedback below.</span></div>
            )}
            {!bankBlocked && windowClosed && (
              <div className="alert alert-warning"><Icon name="alert" size={17} /><span>The assessment window is currently closed by the F&amp;S officer. Please contact them or try again later. You can still give feedback below.</span></div>
            )}

            <div className="p-start-grid">
              <div className="p-start-box"><Icon name="book" size={20} /><strong>10 questions</strong><span>Randomly picked from {state.questionBankCount} active questions in the bank</span></div>
              <div className="p-start-box"><Icon name="checkCircle" size={20} /><strong>7 correct to pass</strong><span>7 or more marks → attendance marked <b>Present</b></span></div>
              <div className="p-start-box"><Icon name="clock" size={20} /><strong>{state.retakeAvailable ? 'Retake available' : 'One attempt'}</strong><span>{state.retakeAvailable ? 'Continue until you score 7 or more' : 'You can move between questions before submitting'}</span></div>
            </div>

            {startError && <div className="alert alert-danger"><Icon name="alert" size={16} /><span>{startError}</span></div>}

            <div className="p-action-row">
              <button type="button" className="btn btn-primary btn-lg" onClick={state.attemptInProgress ? resume : start} disabled={starting || bankBlocked || windowClosed}>
                {starting ? 'Preparing your questions…' : state.attemptInProgress ? 'Resume assessment' : state.retakeAvailable ? 'Start retake assessment' : 'Start assessment'} {!starting && <Icon name="play" size={16} />}
              </button>
              <span className="p-or">or</span>
              {!state.feedbackSubmitted ? (
                <button type="button" className="btn btn-ghost" onClick={() => setStep('feedback')}><Icon name="star" size={16} /> Give feedback first</button>
              ) : (
                <span className="pill pill-green"><Icon name="checkCircle" size={13} /> Feedback submitted</span>
              )}
            </div>
          </section>
        )}

        {/* ---------------- Step: quiz ---------------- */}
        {state && step === 'quiz' && quiz && question && (
          <section className="participant-card p-quiz-card">
            <div className="quiz-head">
              <div>
                <span className="eyebrow">Question {current + 1} of {quiz.totalQuestions}</span>
                <h2>{quiz.trainingName}</h2>
              </div>
              <span className="pill pill-blue"><Icon name="user" size={13} /> {quiz.participantName}</span>
            </div>
            <div className="quiz-progress">
              <div className="quiz-progress-bar"><div style={{ width: `${(answeredCount / quiz.totalQuestions) * 100}%` }} /></div>
              <span>{answeredCount} of {quiz.totalQuestions} answered</span>
            </div>

            <div className="quiz-question">
              <h3><span className="q-num">Q{current + 1}</span> {question.questionText}</h3>
              <div className="quiz-options" role="radiogroup" aria-label={`Options for question ${current + 1}`}>
                {LETTERS.map((letter) => {
                  const text = question[`option${letter}`];
                  const selected = answers[current] === letter;
                  return (
                    <button
                      key={letter}
                      type="button"
                      role="radio"
                      aria-checked={selected}
                      className={`quiz-option ${selected ? 'selected' : ''}`}
                      onClick={() => choose(letter)}
                    >
                      <span className="quiz-letter">{letter}</span>
                      <span className="quiz-option-text">{text}</span>
                      <span className="quiz-radio">{selected && <Icon name="check" size={15} />}</span>
                    </button>
                  );
                })}
              </div>
            </div>

            {submitError && <div className="alert alert-danger"><Icon name="alert" size={16} /><span>{submitError}</span></div>}

            <div className="quiz-nav">
              <button type="button" className="btn btn-ghost" onClick={() => setCurrent((c) => Math.max(0, c - 1))} disabled={current === 0}>
                <Icon name="chevronLeft" size={16} /> Previous
              </button>
              <div className="quiz-dots" aria-label="Question navigation">
                {quiz.questions.map((_, i) => (
                  <button
                    key={i}
                    type="button"
                    className={`quiz-dot ${i === current ? 'current' : ''} ${answers[i] ? 'answered' : ''}`}
                    onClick={() => setCurrent(i)}
                    aria-label={`Go to question ${i + 1}${answers[i] ? ' (answered)' : ''}`}
                  >{i + 1}</button>
                ))}
              </div>
              {current < quiz.totalQuestions - 1 ? (
                <button type="button" className="btn btn-primary" onClick={() => setCurrent((c) => Math.min(quiz.totalQuestions - 1, c + 1))}>
                  Next question <Icon name="chevronRight" size={16} />
                </button>
              ) : (
                <button type="button" className="btn btn-success" onClick={requestSubmit} disabled={submitting}>
                  {submitting ? 'Submitting…' : 'Submit assessment'} {!submitting && <Icon name="checkCircle" size={16} />}
                </button>
              )}
            </div>
            {current < quiz.totalQuestions - 1 && (
              <div className="quiz-submit-early">
                <button type="button" className="btn btn-ghost btn-sm" onClick={requestSubmit} disabled={submitting}>
                  <Icon name="checkCircle" size={15} /> Submit now ({answeredCount}/{quiz.totalQuestions} answered)
                </button>
              </div>
            )}
            <p className="p-help"><Icon name="info" size={14} /> One attempt only. Check your answers before submitting; you cannot change them afterwards.</p>
          </section>
        )}

        {/* ---------------- Step: result ---------------- */}
        {state && state.attemptSubmitted && step === 'result' && result && (
          <section className="participant-card">
            <div className={`result-hero ${result.passed ? 'result-pass' : 'result-fail'}`}>
              <div className="result-icon"><Icon name={result.passed ? 'award' : 'alert'} size={34} /></div>
              <span className="eyebrow">Assessment result</span>
              <div className="result-score"><strong>{result.score}</strong><span>/ {result.total}</span></div>
              <h2>{result.passed ? 'Congratulations, you passed!' : 'Not qualified this time'}</h2>
              <p>{result.message}</p>
              <div className="result-tags">
                <span className={`pill ${result.passed ? 'pill-green' : 'pill-red'}`}><Icon name={result.passed ? 'checkCircle' : 'xCircle'} size={14} /> Attendance: {result.passed ? 'Present' : 'Absent'}</span>
                <span className="pill pill-blue">{result.percentage}% score</span>
                <span className="pill pill-grey">Pass mark {state.passMark}/10</span>
                {state.retakeAvailable && <span className="pill pill-amber">Retake available · Attempt {state.attemptCount + 1} · Unlimited until 7/10</span>}
              </div>
            </div>

            <div className="p-action-row p-action-center">
              {state.retakeAvailable && (
                <button type="button" className="btn btn-primary btn-lg" onClick={() => { setResult(null); setStep('start'); }}>
                  <Icon name="refresh" size={16} /> Start retake assessment
                </button>
              )}
              {!state.feedbackSubmitted && !feedbackDone ? (
                <button type="button" className="btn btn-primary btn-lg" onClick={() => { setStep('feedback'); setTimeout(() => quizTopRef.current?.scrollIntoView({ behavior: 'smooth', block: 'start' }), 30); }}>
                  <Icon name="star" size={17} /> Share your feedback
                </button>
              ) : (
                <span className="pill pill-green pill-lg"><Icon name="checkCircle" size={15} /> Feedback submitted – thank you!</span>
              )}
              <button type="button" className="btn btn-ghost" onClick={resetParticipant}><Icon name="refresh" size={15} /> Done</button>
            </div>

            {result.review?.length > 0 && (
              <details className="review-details">
                <summary><Icon name="eye" size={16} /> Review your answers ({result.score} correct of {result.review.length})</summary>
                <div className="review-list">
                  {result.review.map((r, i) => {
                    const selectedText = r.selectedOption ? r.options[LETTERS.indexOf(r.selectedOption)] : null;
                    const correctText = r.options[LETTERS.indexOf(r.correctOption)];
                    return (
                      <article key={r.questionId || i} className={`review-item ${r.correct ? 'review-correct' : 'review-wrong'}`}>
                        <div className="review-q"><span className="q-num">Q{i + 1}</span> {r.questionText}</div>
                        <div className="review-a">
                          <span className={r.correct ? 'ok' : 'bad'}><Icon name={r.correct ? 'checkCircle' : 'xCircle'} size={15} /> Your answer: {r.selectedOption ? `${r.selectedOption} – ${selectedText}` : 'Not answered'}</span>
                          {!r.correct && <span className="ok"><Icon name="checkCircle" size={15} /> Correct answer: {r.correctOption} – {correctText}</span>}
                        </div>
                      </article>
                    );
                  })}
                </div>
              </details>
            )}
          </section>
        )}

        {/* ---------------- Step: feedback ---------------- */}
        {state && step === 'feedback' && !state.feedbackSubmitted && (
          <section className="participant-card">
            <div className="p-step-head">
              <span className="step-badge">3</span>
              <div>
                <h2>Training feedback</h2>
                <p>Rate each item from 1 star (poor) to 5 stars (excellent), and add your remarks. Your feedback goes to the F&amp;S department.</p>
              </div>
            </div>

            <p className="scale-note">
              <b>Rating scale:</b> 1 Star – Poor &nbsp;·&nbsp; 2 Stars – Fair &nbsp;·&nbsp; 3 Stars – Good &nbsp;·&nbsp; 4 Stars – Very Good &nbsp;·&nbsp; 5 Stars – Excellent
            </p>
            <div className="feedback-form">
              <StarInput label="Trainer" hint="Rate the effectiveness of the trainer" name="trainer" value={feedback.trainerRating} onChange={(v) => { setFeedback((f) => ({ ...f, trainerRating: v })); setFeedbackErrors((e) => ({ ...e, trainerRating: undefined, form: undefined })); }} />
              {feedbackErrors.trainerRating && <span className="field-error">{feedbackErrors.trainerRating}</span>}
              <StarInput label="Training Content" hint="Rate the relevance and quality of the training content" name="content" value={feedback.contentRating} onChange={(v) => { setFeedback((f) => ({ ...f, contentRating: v })); setFeedbackErrors((e) => ({ ...e, contentRating: undefined, form: undefined })); }} />
              {feedbackErrors.contentRating && <span className="field-error">{feedbackErrors.contentRating}</span>}
              <StarInput label="Training Duration" hint="Rate the adequacy of the training duration" name="duration" value={feedback.durationRating} onChange={(v) => { setFeedback((f) => ({ ...f, durationRating: v })); setFeedbackErrors((e) => ({ ...e, durationRating: undefined, form: undefined })); }} />
              {feedbackErrors.durationRating && <span className="field-error">{feedbackErrors.durationRating}</span>}
              <StarInput label="Training Facility" hint="Rate the training venue and facilities" name="facility" value={feedback.facilityRating} onChange={(v) => { setFeedback((f) => ({ ...f, facilityRating: v })); setFeedbackErrors((e) => ({ ...e, facilityRating: undefined, form: undefined })); }} />
              {feedbackErrors.facilityRating && <span className="field-error">{feedbackErrors.facilityRating}</span>}

              <label className="field">
                <span className="field-label">Remarks <em className="optional">(optional, up to 2000 characters)</em></span>
                <span className="field-hint">Provide any comments or suggestions for improvement.</span>
                <textarea
                  rows={4}
                  maxLength={2000}
                  value={feedback.remarks}
                  onChange={(e) => setFeedback((f) => ({ ...f, remarks: e.target.value }))}
                  placeholder="What did you find most useful? What could be improved for the next batch?"
                />
                <span className="field-hint">{feedback.remarks.length} / 2000 characters</span>
              </label>

              {feedbackErrors.form && <div className="alert alert-danger"><Icon name="alert" size={16} /><span>{feedbackErrors.form}</span></div>}

              <div className="p-action-row">
                <button type="button" className="btn btn-primary btn-lg" onClick={submitFeedback} disabled={feedbackBusy}>
                  {feedbackBusy ? 'Submitting…' : 'Submit feedback'} {!feedbackBusy && <Icon name="check" size={17} />}
                </button>
                {!state.attemptSubmitted && (
                  <button type="button" className="btn btn-ghost" onClick={() => setStep(state.attemptSubmitted ? 'result' : 'start')}>
                    <Icon name="arrowLeft" size={16} /> Back to assessment
                  </button>
                )}
                {state.attemptSubmitted && (
                  <button type="button" className="btn btn-ghost" onClick={() => setStep('result')}>
                    <Icon name="arrowLeft" size={16} /> Back to result
                  </button>
                )}
              </div>
            </div>
          </section>
        )}

        {/* ---------------- Step: thanks ---------------- */}
        {state && (step === 'thanks' || (state.feedbackSubmitted && step !== 'result' && step !== 'feedback')) && (
          <section className="participant-card p-thanks">
            <div className="p-thanks-icon"><Icon name="checkCircle" size={36} /></div>
            <h2>Thank you, {state.name.split(' ')[0]}!</h2>
            <p>Your feedback has been submitted to the Fire &amp; Safety department.</p>
            <div className="p-thanks-summary">
              <div><span>Assessment</span><strong>{state.attemptSubmitted ? `${state.score} / ${state.totalQuestions}` : 'Not attempted'}</strong></div>
              <div><span>Attendance</span><strong>{state.attendanceStatus === 'PRESENT' ? 'Present' : state.attendanceStatus === 'ABSENT' ? 'Absent' : 'Awaiting assessment'}</strong></div>
              <div><span>Feedback</span><strong>Submitted</strong></div>
            </div>
            <div className="p-action-row p-action-center">
              {state.attemptSubmitted && result && (
                <button type="button" className="btn btn-ghost" onClick={() => setStep('result')}><Icon name="eye" size={16} /> View my result</button>
              )}
              <button type="button" className="btn btn-primary" onClick={resetParticipant}><Icon name="refresh" size={16} /> Finish</button>
            </div>
          </section>
        )}
      </main>

      <ParticipantFooter />

      {confirmSubmit && (
        <ConfirmDialog
          title="Submit your assessment?"
          message={`You have answered all ${quiz?.totalQuestions || 10} questions. Once submitted you cannot change your answers or try again. Submit now?`}
          confirmLabel="Submit assessment"
          busy={submitting}
          onConfirm={doSubmit}
          onClose={() => setConfirmSubmit(false)}
        />
      )}
    </div>
  );
}
