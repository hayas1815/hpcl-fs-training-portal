package com.hpcl.fs.training.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hpcl.fs.training.domain.AppUser;
import com.hpcl.fs.training.domain.AssessmentAttempt;
import com.hpcl.fs.training.domain.Attendance;
import com.hpcl.fs.training.domain.AttendanceStatus;
import com.hpcl.fs.training.domain.AuditLog;
import com.hpcl.fs.training.domain.Employee;
import com.hpcl.fs.training.domain.Feedback;
import com.hpcl.fs.training.domain.Question;
import com.hpcl.fs.training.domain.SessionTrainer;
import com.hpcl.fs.training.domain.TrainingSession;
import com.hpcl.fs.training.domain.TrainingType;
import com.hpcl.fs.training.dto.AuditDtos;
import com.hpcl.fs.training.repository.AssessmentAttemptRepository;
import com.hpcl.fs.training.repository.AttendanceRepository;
import com.hpcl.fs.training.repository.AuditLogRepository;
import com.hpcl.fs.training.repository.EmployeeRepository;
import com.hpcl.fs.training.repository.FeedbackRepository;
import com.hpcl.fs.training.repository.QuestionRepository;
import com.hpcl.fs.training.repository.TrainingSessionRepository;
import com.hpcl.fs.training.repository.TrainingTypeRepository;
import com.hpcl.fs.training.web.ApiException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Records every meaningful action performed in the portal on FS_AUDIT_LOG and can undo
 * (or recover) recorded actions from the typed snapshots stored with each audit entry.
 */
@Service
public class AuditService {

    public static final String CATEGORY_SESSION = "SESSION";
    public static final String CATEGORY_ATTENDANCE = "ATTENDANCE";
    public static final String CATEGORY_ASSESSMENT = "ASSESSMENT";
    public static final String CATEGORY_FEEDBACK = "FEEDBACK";
    public static final String CATEGORY_EMPLOYEE = "EMPLOYEE";
    public static final String CATEGORY_QUESTION = "QUESTION";
    public static final String CATEGORY_TRAINING_TYPE = "TRAINING_TYPE";
    public static final String CATEGORY_AUTH = "AUTH";
    public static final String CATEGORY_AUDIT = "AUDIT";

    private final AuditLogRepository auditLogRepository;
    private final TrainingSessionRepository sessionRepository;
    private final TrainingTypeRepository trainingTypeRepository;
    private final EmployeeRepository employeeRepository;
    private final AttendanceRepository attendanceRepository;
    private final AssessmentAttemptRepository attemptRepository;
    private final FeedbackRepository feedbackRepository;
    private final QuestionRepository questionRepository;
    private final ObjectMapper objectMapper;

    public AuditService(AuditLogRepository auditLogRepository,
                        TrainingSessionRepository sessionRepository,
                        TrainingTypeRepository trainingTypeRepository,
                        EmployeeRepository employeeRepository,
                        AttendanceRepository attendanceRepository,
                        AssessmentAttemptRepository attemptRepository,
                        FeedbackRepository feedbackRepository,
                        QuestionRepository questionRepository,
                        ObjectMapper objectMapper) {
        this.auditLogRepository = auditLogRepository;
        this.sessionRepository = sessionRepository;
        this.trainingTypeRepository = trainingTypeRepository;
        this.employeeRepository = employeeRepository;
        this.attendanceRepository = attendanceRepository;
        this.attemptRepository = attemptRepository;
        this.feedbackRepository = feedbackRepository;
        this.questionRepository = questionRepository;
        this.objectMapper = objectMapper;
    }

    // ------------------------------------------------------------------
    // Recording
    // ------------------------------------------------------------------

    public AuditLog record(String action, String category, String entityType, String entityId, String entityLabel,
                           String summary, Object details, String undoType, Object undoPayload) {
        return recordAs(null, action, category, entityType, entityId, entityLabel, summary, details, undoType, undoPayload);
    }

    public AuditLog recordAs(String actor, String action, String category, String entityType, String entityId,
                             String entityLabel, String summary, Object details, String undoType, Object undoPayload) {
        AuditLog log = new AuditLog();
        String resolvedActor = actor == null || actor.isBlank() ? currentActor() : actor;
        log.setActor(truncate(resolvedActor, 80));
        log.setAction(truncate(action, 60));
        log.setCategory(truncate(category, 30));
        log.setEntityType(truncate(entityType, 40));
        log.setEntityId(truncate(entityId, 64));
        log.setEntityLabel(truncate(entityLabel, 255));
        log.setSummary(truncate(summary, 1000));
        log.setDetailsJson(details == null ? null : toJson(details));
        boolean undoable = undoType != null && undoPayload != null;
        log.setUndoable(undoable);
        log.setUndoType(undoable ? truncate(undoType, 50) : null);
        log.setUndoPayloadJson(undoable ? toJson(undoPayload) : null);
        log.setUndone(false);
        return auditLogRepository.save(log);
    }

    // ------------------------------------------------------------------
    // Querying
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public AuditDtos.AuditPageDto search(String q, String category, Boolean undoable, int page, int size) {
        String query = q == null || q.isBlank() ? null : q.trim().toLowerCase(Locale.ROOT);
        String cat = category == null || category.isBlank() ? null : category.trim().toUpperCase(Locale.ROOT);
        int safeSize = Math.min(Math.max(size, 5), 100);
        int safePage = Math.max(page, 0);
        Page<AuditLog> result = auditLogRepository.search(query, cat, undoable, PageRequest.of(safePage, safeSize));
        List<AuditDtos.AuditLogDto> content = result.getContent().stream().map(this::toDto).toList();
        return new AuditDtos.AuditPageDto(content, result.getTotalElements(), result.getNumber(), result.getSize(), result.getTotalPages());
    }

    // ------------------------------------------------------------------
    // Undo
    // ------------------------------------------------------------------

    @Transactional
    public AuditDtos.UndoResponse undo(String id) {
        AuditLog log = auditLogRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Audit entry not found."));
        if (!log.isUndoable() || log.getUndoType() == null) {
            throw ApiException.badRequest("This action cannot be undone.");
        }
        if (log.isUndone()) {
            throw ApiException.conflict("This action has already been undone.");
        }

        String message = switch (log.getUndoType()) {
            case "SESSION_CREATE" -> undoSessionCreate(payload(log, AuditSnapshots.SessionFull.class));
            case "SESSION_UPDATE" -> undoSessionUpdate(payload(log, AuditSnapshots.SessionFull.class));
            case "SESSION_DELETE" -> undoSessionDelete(payload(log, AuditSnapshots.SessionFull.class));
            case "SESSION_ASSESSMENT_OPEN" -> undoAssessmentOpen(payload(log, AuditSnapshots.SessionAssessmentOpenUndo.class));
            case "ATTENDANCE_ADD" -> undoAttendanceAdd(payload(log, AuditSnapshots.AttendanceAddUndo.class));
            case "ATTENDANCE_REMOVE" -> undoAttendanceRemove(payload(log, AuditSnapshots.AttendanceFull.class));
            case "ATTEMPT_RESET" -> undoAttemptReset(payload(log, AuditSnapshots.AttendanceResetUndo.class));
            case "ASSESSMENT_SUBMIT" -> undoAssessmentSubmit(payload(log, AuditSnapshots.AssessmentSubmitUndo.class));
            case "FEEDBACK_SUBMIT" -> undoFeedbackSubmit(payload(log, AuditSnapshots.FeedbackDeleteUndo.class));
            case "EMPLOYEE_CREATE" -> undoEmployeeCreate(payload(log, AuditSnapshots.EmployeeSnapshot.class));
            case "EMPLOYEE_IMPORT" -> undoEmployeeImport(payload(log, AuditSnapshots.EmployeeImportUndo.class));
            case "QUESTION_CREATE" -> undoQuestionCreate(payload(log, AuditSnapshots.QuestionSnapshot.class));
            case "QUESTION_UPDATE" -> undoQuestionUpdate(payload(log, AuditSnapshots.QuestionSnapshot.class));
            case "QUESTION_DELETE" -> undoQuestionDelete(payload(log, AuditSnapshots.QuestionSnapshot.class));
            case "QUESTION_IMPORT" -> undoQuestionImport(payload(log, AuditSnapshots.QuestionImportUndo.class));
            case "TRAINING_TYPE_CREATE" -> undoTrainingTypeCreate(payload(log, AuditSnapshots.TrainingTypeSnapshot.class));
            case "TRAINING_TYPE_UPDATE" -> undoTrainingTypeUpdate(payload(log, AuditSnapshots.TrainingTypeSnapshot.class));
            default -> throw ApiException.badRequest("Undo is not supported for this action type.");
        };

        String actor = currentActor();
        log.setUndone(true);
        log.setUndoneAt(LocalDateTime.now());
        log.setUndoneBy(truncate(actor, 80));
        auditLogRepository.save(log);

        Map<String, Object> undoDetails = new LinkedHashMap<>();
        undoDetails.put("undoneEntryId", log.getId());
        undoDetails.put("originalAction", log.getAction());
        undoDetails.put("undoType", log.getUndoType());
        recordAs(actor, "UNDO", CATEGORY_AUDIT, "AuditLog", log.getId(), log.getAction(),
                "Undid: " + log.getSummary(), undoDetails, null, null);

        return new AuditDtos.UndoResponse(message, toDto(log));
    }

    private <T> T payload(AuditLog log, Class<T> type) {
        if (log.getUndoPayloadJson() == null || log.getUndoPayloadJson().isBlank()) {
            throw ApiException.conflict("The recovery data for this action is missing.");
        }
        try {
            return objectMapper.readValue(log.getUndoPayloadJson(), type);
        } catch (Exception ex) {
            throw ApiException.conflict("The recovery data for this action could not be read.");
        }
    }

    // ------------------------------------------------------------------
    // Session undo handlers
    // ------------------------------------------------------------------

    private String undoSessionCreate(AuditSnapshots.SessionFull full) {
        String sessionId = full.session().id();
        TrainingSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> ApiException.conflict("The training session from this action no longer exists."));
        deleteSessionCascade(session);
        return "Training session " + full.session().sessionCode() + " and its attendance records were removed.";
    }

    private String undoSessionUpdate(AuditSnapshots.SessionFull before) {
        AuditSnapshots.SessionCore core = before.session();
        TrainingSession session = sessionRepository.findById(core.id())
                .orElseThrow(() -> ApiException.conflict("The training session from this action no longer exists."));
        TrainingType type = trainingTypeRepository.findById(core.trainingTypeId())
                .orElseThrow(() -> ApiException.conflict("The training programme from this snapshot no longer exists."));
        applySessionCore(session, core, type);
        return "Training session " + session.getSessionCode() + " was restored to its previous details.";
    }

    private String undoSessionDelete(AuditSnapshots.SessionFull full) {
        AuditSnapshots.SessionCore core = full.session();
        if (sessionRepository.existsById(core.id())) {
            throw ApiException.conflict("A training session with this reference already exists again.");
        }
        boolean codeInUse = sessionRepository.findBySessionCodeStartingWith(core.sessionCode()).stream()
                .anyMatch(s -> s.getSessionCode().equals(core.sessionCode()));
        if (codeInUse) {
            throw ApiException.conflict("Cannot recover this session because session code " + core.sessionCode() + " has been reused by another session.");
        }
        if (sessionRepository.findByAccessToken(core.accessToken()).isPresent()) {
            throw ApiException.conflict("Cannot recover this session because its participant link is now used by another session.");
        }
        TrainingType type = trainingTypeRepository.findById(core.trainingTypeId())
                .orElseThrow(() -> ApiException.conflict("Cannot recover this session because its training programme no longer exists."));

        TrainingSession session = new TrainingSession();
        session.setId(core.id());
        session.setSessionCode(core.sessionCode());
        session.setAccessToken(core.accessToken());
        session = applySessionCore(session, core, type);

        Map<String, Attendance> attendanceById = new HashMap<>();
        List<AuditSnapshots.AttendanceState> attendanceStates = full.attendance() == null ? List.of() : full.attendance();
        for (AuditSnapshots.AttendanceState state : attendanceStates) {
            Employee employee = resolveEmployee(state);
            Attendance att = new Attendance();
            att.setId(state.id());
            att.setSession(session);
            att.setEmployee(employee);
            att.setStatus(AttendanceStatus.valueOf(state.status()));
            att.setScore(state.score());
            att.setTotalQuestions(state.totalQuestions());
            att.setAttemptedAt(state.attemptedAt());
            att.setAddedAt(state.addedAt());
            attendanceRepository.save(att);
            attendanceById.put(state.id(), att);
        }
        attendanceRepository.flush();

        List<AuditSnapshots.Attempt> attempts = full.attempts() == null ? List.of() : full.attempts();
        for (AuditSnapshots.Attempt snapshot : attempts) {
            Attendance att = attendanceRepository.findById(snapshot.attendanceId()).orElse(null);
            if (att == null) continue;
            AssessmentAttempt attempt = new AssessmentAttempt();
            attempt.setId(snapshot.id());
            attempt.setAttendance(att);
            attempt.setAttemptNumber(snapshot.attemptNumber());
            attempt.setQuestionIds(snapshot.questionIds());
            attempt.setSelectedAnswers(snapshot.selectedAnswers());
            attempt.setScore(snapshot.score());
            attempt.setPassed(snapshot.passed());
            attempt.setStartedAt(snapshot.startedAt());
            attempt.setSubmittedAt(snapshot.submittedAt());
            attemptRepository.save(attempt);
        }
        List<AuditSnapshots.Feedback> feedbacks = full.feedback() == null ? List.of() : full.feedback();
        for (AuditSnapshots.Feedback snapshot : feedbacks) {
            Attendance att = attendanceRepository.findById(snapshot.attendanceId()).orElse(null);
            if (att == null) continue;
            Feedback feedback = new Feedback();
            feedback.setId(snapshot.id());
            feedback.setAttendance(att);
            feedback.setTrainerRating(snapshot.trainerRating());
            feedback.setContentRating(snapshot.contentRating());
            feedback.setDurationRating(snapshot.durationRating());
            feedback.setFacilityRating(snapshot.facilityRating());
            feedback.setRemarks(snapshot.remarks());
            feedback.setSubmittedAt(snapshot.submittedAt());
            feedbackRepository.save(feedback);
        }
        attemptRepository.flush();
        feedbackRepository.flush();
        return "Training session " + core.sessionCode() + " was recovered with " + attendanceById.size()
                + " attendance record(s), " + attempts.size() + " attempt(s) and " + feedbacks.size() + " feedback response(s).";
    }

    private TrainingSession applySessionCore(TrainingSession session, AuditSnapshots.SessionCore core, TrainingType type) {
        session.setTrainingType(type);
        session.setCustomTrainingName(core.customTrainingName());
        session.setDateFrom(core.dateFrom());
        session.setDateTo(core.dateTo());
        session.setDuration(core.duration());
        session.setTrainingHours(core.trainingHours());
        session.setVenue(core.venue());
        session.setAssessmentOpen(core.assessmentOpen());
        if (core.createdBy() != null) session.setCreatedBy(core.createdBy());
        if (core.createdAt() != null) session.setCreatedAt(core.createdAt());
        List<SessionTrainer> trainers = new ArrayList<>();
        List<AuditSnapshots.Trainer> trainerSnapshots = core.trainers() == null ? List.of() : core.trainers();
        int index = 0;
        for (AuditSnapshots.Trainer t : trainerSnapshots) {
            int order = t.sortOrder() >= 0 ? t.sortOrder() : index;
            trainers.add(SessionTrainer.of(session, t.trainerName(), t.employeeNo(), order));
            index++;
        }
        session.replaceTrainers(trainers);
        return sessionRepository.saveAndFlush(session);
    }

    private void deleteSessionCascade(TrainingSession session) {
        List<Attendance> attendance = attendanceRepository.findBySessionId(session.getId());
        List<String> ids = attendance.stream().map(Attendance::getId).toList();
        if (!ids.isEmpty()) {
            attemptRepository.deleteByAttendanceIdIn(ids);
            feedbackRepository.deleteByAttendanceIdIn(ids);
            attemptRepository.flush();
            feedbackRepository.flush();
            attendanceRepository.deleteAll(attendance);
            attendanceRepository.flush();
        }
        sessionRepository.delete(session);
        sessionRepository.flush();
    }

    private String undoAssessmentOpen(AuditSnapshots.SessionAssessmentOpenUndo payload) {
        TrainingSession session = sessionRepository.findById(payload.sessionId())
                .orElseThrow(() -> ApiException.conflict("The training session from this action no longer exists."));
        session.setAssessmentOpen(payload.previousOpen());
        sessionRepository.save(session);
        return "Assessment window for " + session.getSessionCode() + " was restored to "
                + (payload.previousOpen() ? "open" : "closed") + ".";
    }

    // ------------------------------------------------------------------
    // Attendance / assessment / feedback undo handlers
    // ------------------------------------------------------------------

    private String undoAttendanceAdd(AuditSnapshots.AttendanceAddUndo payload) {
        List<String> ids = payload.attendanceIds() == null ? List.of() : payload.attendanceIds();
        List<Attendance> existing = attendanceRepository.findAllById(ids);
        if (existing.isEmpty()) {
            throw ApiException.conflict("The added attendance records no longer exist.");
        }
        List<String> existingIds = existing.stream().map(Attendance::getId).toList();
        attemptRepository.deleteByAttendanceIdIn(existingIds);
        feedbackRepository.deleteByAttendanceIdIn(existingIds);
        attemptRepository.flush();
        feedbackRepository.flush();
        attendanceRepository.deleteAll(existing);
        attendanceRepository.flush();
        return "Removed " + existing.size() + " attendee record(s) that were added by this action.";
    }

    private String undoAttendanceRemove(AuditSnapshots.AttendanceFull payload) {
        AuditSnapshots.AttendanceState state = payload.attendance();
        TrainingSession session = sessionRepository.findById(state.sessionId())
                .orElseThrow(() -> ApiException.conflict("Cannot restore the attendee because the training session no longer exists."));
        Employee employee = resolveEmployee(state);
        if (attendanceRepository.existsById(state.id())
                || attendanceRepository.findBySessionIdAndEmployeeEmpNo(session.getId(), employee.getEmpNo()).isPresent()) {
            throw ApiException.conflict("Cannot restore " + employee.getEmpNo() + " – " + employee.getName()
                    + " because the employee is already on the attendance list.");
        }
        Attendance att = new Attendance();
        att.setId(state.id());
        att.setSession(session);
        att.setEmployee(employee);
        att.setStatus(AttendanceStatus.valueOf(state.status()));
        att.setScore(state.score());
        att.setTotalQuestions(state.totalQuestions());
        att.setAttemptedAt(state.attemptedAt());
        att.setAddedAt(state.addedAt());
        attendanceRepository.saveAndFlush(att);

        Attendance managed = attendanceRepository.findById(state.id()).orElse(att);
        List<AuditSnapshots.Attempt> attempts = payload.attempts() == null ? List.of() : payload.attempts();
        for (AuditSnapshots.Attempt snapshot : attempts) {
            AssessmentAttempt attempt = new AssessmentAttempt();
            attempt.setId(snapshot.id());
            attempt.setAttendance(managed);
            attempt.setAttemptNumber(snapshot.attemptNumber());
            attempt.setQuestionIds(snapshot.questionIds());
            attempt.setSelectedAnswers(snapshot.selectedAnswers());
            attempt.setScore(snapshot.score());
            attempt.setPassed(snapshot.passed());
            attempt.setStartedAt(snapshot.startedAt());
            attempt.setSubmittedAt(snapshot.submittedAt());
            attemptRepository.save(attempt);
        }
        List<AuditSnapshots.Feedback> feedbacks = payload.feedback() == null ? List.of() : payload.feedback();
        for (AuditSnapshots.Feedback snapshot : feedbacks) {
            Feedback feedback = new Feedback();
            feedback.setId(snapshot.id());
            feedback.setAttendance(managed);
            feedback.setTrainerRating(snapshot.trainerRating());
            feedback.setContentRating(snapshot.contentRating());
            feedback.setDurationRating(snapshot.durationRating());
            feedback.setFacilityRating(snapshot.facilityRating());
            feedback.setRemarks(snapshot.remarks());
            feedback.setSubmittedAt(snapshot.submittedAt());
            feedbackRepository.save(feedback);
        }
        attemptRepository.flush();
        feedbackRepository.flush();
        return "Restored " + employee.getEmpNo() + " – " + employee.getName() + " to session " + session.getSessionCode()
                + " (with " + attempts.size() + " attempt(s) and " + feedbacks.size() + " feedback response(s)).";
    }

    private String undoAttemptReset(AuditSnapshots.AttendanceResetUndo payload) {
        AuditSnapshots.AttendanceState previous = payload.previous();
        Attendance att = attendanceRepository.findById(previous.id())
                .orElseThrow(() -> ApiException.conflict("The attendee record from this action no longer exists."));
        att.setStatus(AttendanceStatus.valueOf(previous.status()));
        att.setScore(previous.score());
        att.setTotalQuestions(previous.totalQuestions());
        att.setAttemptedAt(previous.attemptedAt());
        attendanceRepository.save(att);
        return "Assessment status for " + previous.empNo() + " – " + previous.employeeName() + " was restored.";
    }

    private String undoAssessmentSubmit(AuditSnapshots.AssessmentSubmitUndo payload) {
        Attendance att = attendanceRepository.findById(payload.attendanceId()).orElse(null);
        AssessmentAttempt attempt = attemptRepository.findById(payload.attemptId()).orElse(null);
        if (att == null || attempt == null) {
            throw ApiException.conflict("The assessment records from this action no longer exist.");
        }
        att.setStatus(AttendanceStatus.valueOf(payload.previousStatus()));
        att.setScore(payload.previousScore());
        att.setTotalQuestions(payload.previousTotalQuestions());
        att.setAttemptedAt(payload.previousAttemptedAt());
        attendanceRepository.save(att);

        attempt.setSelectedAnswers(null);
        attempt.setScore(null);
        attempt.setPassed(null);
        attempt.setSubmittedAt(null);
        attemptRepository.save(attempt);
        return "Assessment submission for " + att.getEmployee().getEmpNo() + " – " + att.getEmployee().getName()
                + " was reverted. The participant can submit the assessment again.";
    }

    private String undoFeedbackSubmit(AuditSnapshots.FeedbackDeleteUndo payload) {
        Feedback feedback = feedbackRepository.findById(payload.feedbackId()).orElse(null);
        if (feedback == null) {
            throw ApiException.conflict("The feedback record from this action no longer exists.");
        }
        feedbackRepository.delete(feedback);
        feedbackRepository.flush();
        return "The submitted feedback was removed; the participant can submit feedback again.";
    }

    // ------------------------------------------------------------------
    // Employee undo handlers
    // ------------------------------------------------------------------

    private String undoEmployeeCreate(AuditSnapshots.EmployeeSnapshot snapshot) {
        Employee employee = employeeRepository.findById(snapshot.id()).orElse(null);
        if (employee == null) {
            throw ApiException.conflict("The employee from this action no longer exists.");
        }
        if (attendanceRepository.existsByEmployeeId(employee.getId())) {
            throw ApiException.conflict("Cannot undo adding " + employee.getEmpNo()
                    + " because the employee is already on a training attendance list.");
        }
        employeeRepository.delete(employee);
        employeeRepository.flush();
        return "Employee " + snapshot.empNo() + " – " + snapshot.name() + " was removed from the employee master.";
    }

    private String undoEmployeeImport(AuditSnapshots.EmployeeImportUndo payload) {
        List<String> createdIds = payload.createdIds() == null ? List.of() : payload.createdIds();
        for (String id : createdIds) {
            if (employeeRepository.existsById(id) && attendanceRepository.existsByEmployeeId(id)) {
                throw ApiException.conflict("Cannot undo this import because one of the imported employees is already on a training attendance list.");
            }
        }
        for (String id : createdIds) {
            employeeRepository.findById(id).ifPresent(employeeRepository::delete);
        }
        List<AuditSnapshots.EmployeeSnapshot> updatedBefore = payload.updatedBefore() == null ? List.of() : payload.updatedBefore();
        for (AuditSnapshots.EmployeeSnapshot snapshot : updatedBefore) {
            Employee employee = employeeRepository.findById(snapshot.id()).orElse(null);
            if (employee == null) continue;
            employee.setEmpNo(snapshot.empNo());
            employee.setName(snapshot.name());
            employee.setGrade(snapshot.grade());
            employee.setDesignation(snapshot.designation());
            employee.setDepartment(snapshot.department());
            employee.setSection(snapshot.section());
            employee.setGender(snapshot.gender());
            employee.setEmail(snapshot.email());
            employee.setRoName(snapshot.roName());
            employee.setRoEmail(snapshot.roEmail());
            employee.setActive(snapshot.active());
            if (snapshot.createdAt() != null) employee.setCreatedAt(snapshot.createdAt());
            employeeRepository.save(employee);
        }
        employeeRepository.flush();
        return "Employee import was reverted (" + createdIds.size() + " added record(s) removed, "
                + updatedBefore.size() + " updated record(s) restored).";
    }

    // ------------------------------------------------------------------
    // Question undo handlers
    // ------------------------------------------------------------------

    private String undoQuestionCreate(AuditSnapshots.QuestionSnapshot snapshot) {
        deleteUnusedQuestions(List.of(snapshot.id()));
        return "The added question was removed from the question bank.";
    }

    private String undoQuestionImport(AuditSnapshots.QuestionImportUndo payload) {
        List<String> createdIds = payload.createdIds() == null ? List.of() : payload.createdIds();
        deleteUnusedQuestions(createdIds);
        return "The imported question bank rows (" + createdIds.size() + ") were removed.";
    }

    private void deleteUnusedQuestions(List<String> ids) {
        for (String id : ids) {
            if (questionRepository.existsById(id) && attemptRepository.countByQuestionIdsContaining(id) > 0) {
                throw ApiException.conflict("Cannot undo because a question from this action has already been used in an assessment attempt. Remove it from the bank instead.");
            }
        }
        for (String id : ids) {
            questionRepository.findById(id).ifPresent(questionRepository::delete);
        }
        questionRepository.flush();
    }

    private String undoQuestionUpdate(AuditSnapshots.QuestionSnapshot before) {
        return restoreQuestion(before, "The question was restored to its previous text and options.");
    }

    private String undoQuestionDelete(AuditSnapshots.QuestionSnapshot before) {
        return restoreQuestion(before, "The removed question was restored to the active question bank.");
    }

    private String restoreQuestion(AuditSnapshots.QuestionSnapshot before, String message) {
        Question question = questionRepository.findById(before.id())
                .orElseThrow(() -> ApiException.conflict("The question from this action no longer exists."));
        TrainingType type = trainingTypeRepository.findById(before.trainingTypeId())
                .orElseThrow(() -> ApiException.conflict("The training programme from this snapshot no longer exists."));
        question.setTrainingType(type);
        question.setQuestionText(before.questionText());
        question.setOptionA(before.optionA());
        question.setOptionB(before.optionB());
        question.setOptionC(before.optionC());
        question.setOptionD(before.optionD());
        question.setCorrectOption(before.correctOption());
        question.setActive(before.active());
        if (before.createdAt() != null) question.setCreatedAt(before.createdAt());
        questionRepository.save(question);
        return message;
    }

    // ------------------------------------------------------------------
    // Training type undo handlers
    // ------------------------------------------------------------------

    private String undoTrainingTypeCreate(AuditSnapshots.TrainingTypeSnapshot snapshot) {
        TrainingType type = trainingTypeRepository.findById(snapshot.id())
                .orElseThrow(() -> ApiException.conflict("The training programme from this action no longer exists."));
        if (sessionRepository.existsByTrainingTypeId(type.getId())
                || !questionRepository.findByTrainingTypeIdOrderByCreatedAtAsc(type.getId()).isEmpty()) {
            throw ApiException.conflict("Cannot remove training programme \"" + type.getName()
                    + "\" because it is already used by sessions or questions.");
        }
        trainingTypeRepository.delete(type);
        trainingTypeRepository.flush();
        return "Training programme \"" + snapshot.name() + "\" was removed.";
    }

    private String undoTrainingTypeUpdate(AuditSnapshots.TrainingTypeSnapshot before) {
        TrainingType type = trainingTypeRepository.findById(before.id())
                .orElseThrow(() -> ApiException.conflict("The training programme from this action no longer exists."));
        Optional<TrainingType> nameOwner = trainingTypeRepository.findByNameIgnoreCase(before.name());
        if (nameOwner.isPresent() && !nameOwner.get().getId().equals(type.getId())) {
            throw ApiException.conflict("Cannot restore the training programme name \"" + before.name()
                    + "\" because it is now used by another programme.");
        }
        type.setName(before.name());
        type.setFrequencyMonths(before.frequencyMonths());
        type.setRecurringReport(before.recurringReport());
        type.setApplicableDepartments(before.applicableDepartments());
        type.setActive(before.active());
        type.setSortOrder(before.sortOrder());
        trainingTypeRepository.save(type);
        return "Training programme \"" + before.name() + "\" was restored to its previous details.";
    }

    // ------------------------------------------------------------------
    // Snapshots
    // ------------------------------------------------------------------

    public AuditSnapshots.SessionFull snapshotSession(TrainingSession session) {
        AuditSnapshots.SessionCore core = new AuditSnapshots.SessionCore(
                session.getId(), session.getSessionCode(), session.getAccessToken(),
                session.getTrainingType().getId(), session.getCustomTrainingName(),
                session.getDateFrom(), session.getDateTo(), session.getDuration(), session.getTrainingHours(),
                session.getVenue(), session.isAssessmentOpen(), session.getCreatedBy(), session.getCreatedAt(),
                session.getTrainers().stream()
                        .sorted(Comparator.comparingInt(SessionTrainer::getSortOrder))
                        .map(t -> new AuditSnapshots.Trainer(t.getTrainerName(), t.getEmployeeNo(), t.getSortOrder()))
                        .toList());
        List<Attendance> attendance = attendanceRepository.findBySessionId(session.getId());
        List<String> attendanceIds = attendance.stream().map(Attendance::getId).toList();
        List<AuditSnapshots.Attempt> attempts = new ArrayList<>();
        List<AuditSnapshots.Feedback> feedback = new ArrayList<>();
        if (!attendanceIds.isEmpty()) {
            for (AssessmentAttempt attempt : attemptRepository.findByAttendanceIdIn(attendanceIds)) {
                attempts.add(toAttemptSnapshot(attempt));
            }
            for (Feedback fb : feedbackRepository.findByAttendanceIdIn(attendanceIds)) {
                feedback.add(toFeedbackSnapshot(fb));
            }
        }
        return new AuditSnapshots.SessionFull(core,
                attendance.stream().map(this::toAttendanceState).toList(), attempts, feedback);
    }

    public AuditSnapshots.AttendanceFull snapshotAttendance(Attendance attendance) {
        List<AuditSnapshots.Attempt> attempts = attemptRepository.findByAttendanceIdOrderByStartedAtAsc(attendance.getId())
                .stream().map(this::toAttemptSnapshot).toList();
        List<AuditSnapshots.Feedback> feedback = feedbackRepository.findByAttendanceId(attendance.getId())
                .map(fb -> List.of(toFeedbackSnapshot(fb))).orElse(List.of());
        return new AuditSnapshots.AttendanceFull(toAttendanceState(attendance), attempts, feedback);
    }

    public AuditSnapshots.EmployeeSnapshot snapshotEmployee(Employee e) {
        return new AuditSnapshots.EmployeeSnapshot(e.getId(), e.getEmpNo(), e.getName(), e.getGrade(),
                e.getDesignation(), e.getDepartment(), e.getSection(), e.getGender(), e.getEmail(),
                e.getRoName(), e.getRoEmail(), e.isActive(), e.getCreatedAt());
    }

    public AuditSnapshots.QuestionSnapshot snapshotQuestion(Question q) {
        return new AuditSnapshots.QuestionSnapshot(q.getId(), q.getTrainingType().getId(), q.getQuestionText(),
                q.getOptionA(), q.getOptionB(), q.getOptionC(), q.getOptionD(), q.getCorrectOption(),
                q.isActive(), q.getCreatedAt());
    }

    public AuditSnapshots.TrainingTypeSnapshot snapshotTrainingType(TrainingType t) {
        return new AuditSnapshots.TrainingTypeSnapshot(t.getId(), t.getName(), t.getFrequencyMonths(),
                t.isRecurringReport(), t.getApplicableDepartments(), t.isCustom(), t.isActive(),
                t.getSortOrder(), t.getCreatedAt());
    }

    private AuditSnapshots.AttendanceState toAttendanceState(Attendance a) {
        Employee e = a.getEmployee();
        return new AuditSnapshots.AttendanceState(a.getId(), a.getSession().getId(), e.getId(), e.getEmpNo(),
                e.getName(), a.getStatus().name(), a.getScore(), a.getTotalQuestions(), a.getAttemptedAt(), a.getAddedAt());
    }

    private AuditSnapshots.Attempt toAttemptSnapshot(AssessmentAttempt a) {
        return new AuditSnapshots.Attempt(a.getId(), a.getAttendance().getId(), a.getAttemptNumber(),
                a.getQuestionIds(), a.getSelectedAnswers(), a.getScore(), a.getPassed(), a.getStartedAt(), a.getSubmittedAt());
    }

    private AuditSnapshots.Feedback toFeedbackSnapshot(Feedback f) {
        return new AuditSnapshots.Feedback(f.getId(), f.getAttendance().getId(), f.getTrainerRating(),
                f.getContentRating(), f.getDurationRating(), f.getFacilityRating(), f.getRemarks(), f.getSubmittedAt());
    }

    private Employee resolveEmployee(AuditSnapshots.AttendanceState state) {
        if (state.employeeId() != null) {
            Optional<Employee> byId = employeeRepository.findById(state.employeeId());
            if (byId.isPresent()) return byId.get();
        }
        if (state.empNo() != null) {
            Optional<Employee> byNo = employeeRepository.findByEmpNo(state.empNo());
            if (byNo.isPresent()) return byNo.get();
        }
        throw ApiException.conflict("Cannot recover the record because employee "
                + (state.empNo() != null ? state.empNo() : state.employeeName()) + " no longer exists in the employee master.");
    }

    // ------------------------------------------------------------------
    // Mapping / helpers
    // ------------------------------------------------------------------

    private AuditDtos.AuditLogDto toDto(AuditLog log) {
        Object details = null;
        if (log.getDetailsJson() != null && !log.getDetailsJson().isBlank()) {
            try {
                details = objectMapper.readTree(log.getDetailsJson());
            } catch (Exception ex) {
                details = log.getDetailsJson();
            }
        }
        return new AuditDtos.AuditLogDto(log.getId(), log.getOccurredAt(), log.getActor(), log.getAction(),
                log.getCategory(), log.getEntityType(), log.getEntityId(), log.getEntityLabel(), log.getSummary(),
                details, log.isUndoable(), log.isUndone(), log.getUndoneAt(), log.getUndoneBy(),
                log.isUndoable() && !log.isUndone());
    }

    private String currentActor() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)) {
            String name = auth.getName();
            if (name != null && !name.isBlank() && !"anonymousUser".equals(name)) {
                return name;
            }
        }
        return "system";
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException("Could not store audit snapshot.", ex);
        }
    }

    private static String truncate(String value, int max) {
        if (value == null) return null;
        return value.length() <= max ? value : value.substring(0, max);
    }
}
