package com.hpcl.fs.training.service;

import com.hpcl.fs.training.domain.AssessmentAttempt;
import com.hpcl.fs.training.domain.Attendance;
import com.hpcl.fs.training.domain.AttendanceStatus;
import com.hpcl.fs.training.domain.Employee;
import com.hpcl.fs.training.domain.Feedback;
import com.hpcl.fs.training.domain.Question;
import com.hpcl.fs.training.domain.TrainingSession;
import com.hpcl.fs.training.dto.PublicDtos;
import com.hpcl.fs.training.dto.SessionDtos;
import com.hpcl.fs.training.repository.AssessmentAttemptRepository;
import com.hpcl.fs.training.repository.AttendanceRepository;
import com.hpcl.fs.training.repository.FeedbackRepository;
import com.hpcl.fs.training.repository.QuestionRepository;
import com.hpcl.fs.training.repository.TrainingSessionRepository;
import com.hpcl.fs.training.web.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Participant-facing flow reached through the online link (/participant/{token}):
 * verify employee number -> assessment (10 random questions, 7/10 to pass) -> attendance marked Present -> feedback.
 */
@Service
public class AssessmentService {

    private final TrainingSessionRepository sessionRepository;
    private final AttendanceRepository attendanceRepository;
    private final AssessmentAttemptRepository attemptRepository;
    private final FeedbackRepository feedbackRepository;
    private final QuestionRepository questionRepository;
    private final AuditService auditService;

    @Value("${app.assessment.retake-limit:-1}")
    private int retakeLimit;

    public AssessmentService(TrainingSessionRepository sessionRepository,
                             AttendanceRepository attendanceRepository,
                             AssessmentAttemptRepository attemptRepository,
                             FeedbackRepository feedbackRepository,
                             QuestionRepository questionRepository,
                             AuditService auditService) {
        this.sessionRepository = sessionRepository;
        this.attendanceRepository = attendanceRepository;
        this.attemptRepository = attemptRepository;
        this.feedbackRepository = feedbackRepository;
        this.questionRepository = questionRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public PublicDtos.PublicSessionDto getPublicSession(String token) {
        TrainingSession session = sessionByToken(token);
        long bankCount = questionRepository.countByTrainingTypeIdAndActiveTrue(session.getTrainingType().getId());
        return new PublicDtos.PublicSessionDto(
                TrainingCatalog.displayName(session.getTrainingType(), session.getCustomTrainingName()),
                session.getDateFrom(), session.getDateTo(), session.getDuration(), session.getTrainingHours(), session.getVenue(),
                session.getTrainers().stream().map(t -> new SessionDtos.TrainerDto(t.getEmployeeNo(), t.getTrainerName())).toList(),
                bankCount >= TrainingCatalog.QUESTIONS_PER_TEST, session.isAssessmentOpen());
    }

    @Transactional(readOnly = true)
    public PublicDtos.ParticipantStateDto verify(String token, String empNoRaw) {
        TrainingSession session = sessionByToken(token);
        String empNo = normalizeEmpNo(empNoRaw);
        Attendance attendance = requireAttendance(session, empNo);
        Employee employee = attendance.getEmployee();
        AssessmentAttempt attempt = attemptRepository.findTopByAttendanceIdOrderByStartedAtDesc(attendance.getId()).orElse(null);
        int bankCount = (int) questionRepository.countByTrainingTypeIdAndActiveTrue(session.getTrainingType().getId());
        boolean bankReady = bankCount >= TrainingCatalog.QUESTIONS_PER_TEST;
        boolean evaluationSubmitted = attempt != null && attempt.getSubmittedAt() != null;
        boolean attemptInProgress = attempt != null && attempt.getSubmittedAt() == null;
        boolean feedbackSubmitted = feedbackRepository.existsByAttendanceId(attendance.getId());

        PublicDtos.AssessmentResultDto result = null;
        if (evaluationSubmitted) {
            List<Question> questions = loadInOrder(split(attempt.getQuestionIds()));
            List<String> answers = normalizeStoredAnswers(attempt.getSelectedAnswers(), questions.size());
            result = buildResult(attempt.getScore() == null ? 0 : attempt.getScore(),
                    Boolean.TRUE.equals(attempt.getPassed()), attendance.getStatus(), questions, answers);
        }

        long attemptCount = attemptRepository.countByAttendanceId(attendance.getId());
        boolean failedCanRetake = result != null && !result.passed();
        boolean canStart = ((!evaluationSubmitted || failedCanRetake) && session.isAssessmentOpen() && bankReady);
        String message;
        if (result != null) {
            message = result.passed()
                    ? "Assessment completed - you passed. Attendance is marked Present."
                    : (failedCanRetake
                        ? "Your score is below 7/10. You may take the retake now; a fresh set of questions will be preferred."
                        : "Your score is below 7/10 and no further retake is available. Attendance is Absent.");
        } else if (attemptInProgress) {
            message = "You have an assessment in progress. Continue to resume your saved set of 10 questions.";
        } else if (!bankReady) {
            message = "The assessment is not available yet: the question bank for this training has " + bankCount
                    + " of " + TrainingCatalog.QUESTIONS_PER_TEST + " required questions. You can still submit your training feedback.";
        } else if (!session.isAssessmentOpen()) {
            message = "The assessment window is closed for this session. Please contact the F&S officer.";
        } else {
            message = "You are on the attendance list. Start the assessment when you are ready. You get 10 questions and need 7 correct answers to be marked Present.";
        }

        return new PublicDtos.ParticipantStateDto(
                employee.getEmpNo(), employee.getName(), employee.getDesignation(), employee.getGrade(),
                employee.getDepartment(), employee.getSection(), employee.getEmail(),
                attendance.getStatus().name(), attendance.getScore(), attendance.getTotalQuestions(),
                evaluationSubmitted, attemptInProgress, feedbackSubmitted, canStart, bankReady,
                session.isAssessmentOpen(), bankCount, TrainingCatalog.PASS_MARK, TrainingCatalog.QUESTIONS_PER_TEST,
                (int) attemptCount, retakeLimit, failedCanRetake,
                message, result);
    }

    @Transactional
    public PublicDtos.AssessmentStartDto startAssessment(String token, String empNoRaw) {
        TrainingSession session = sessionByToken(token);
        String empNo = normalizeEmpNo(empNoRaw);
        Attendance attendance = requireAttendance(session, empNo);

        if (!session.isAssessmentOpen()) {
            throw ApiException.conflict("The assessment window is closed for this session. Please contact the F&S officer.");
        }
        AssessmentAttempt attempt = attemptRepository.findTopByAttendanceIdOrderByStartedAtDesc(attendance.getId()).orElse(null);
        if (attempt != null && attempt.getSubmittedAt() != null) {
            if (Boolean.TRUE.equals(attempt.getPassed())) {
                throw ApiException.conflict("You have already passed this assessment (score "
                        + attempt.getScore() + "/" + TrainingCatalog.QUESTIONS_PER_TEST + ").");
            }
            // Latest attempt failed: a new attempt is allowed and the previous question set will be excluded when possible.
        }

        List<Question> bank = questionRepository.findByTrainingTypeIdAndActiveTrueOrderByCreatedAtAsc(session.getTrainingType().getId());
        if (bank.size() < TrainingCatalog.QUESTIONS_PER_TEST) {
            throw ApiException.conflict("The question bank for this training is not ready yet (" + bank.size() + " of "
                    + TrainingCatalog.QUESTIONS_PER_TEST + " required questions). Please contact the F&S officer.");
        }

        List<Question> selected;
        if (attempt == null || attempt.getSubmittedAt() != null) {
            List<Question> pool = new ArrayList<>(bank);
            if (attempt != null) {
                Set<String> previousIds = split(attempt.getQuestionIds()).stream().collect(Collectors.toSet());
                List<Question> freshPool = pool.stream()
                        .filter(q -> !previousIds.contains(q.getId()))
                        .collect(Collectors.toCollection(ArrayList::new));
                if (freshPool.size() >= TrainingCatalog.QUESTIONS_PER_TEST) pool = freshPool;
            }
            Collections.shuffle(pool, new SecureRandom());
            selected = new ArrayList<>(pool.subList(0, TrainingCatalog.QUESTIONS_PER_TEST));
            AssessmentAttempt created = new AssessmentAttempt();
            created.setAttendance(attendance);
            int attemptNumber = (int) attemptRepository.countByAttendanceId(attendance.getId()) + 1;
            created.setAttemptNumber(attemptNumber);
            created.setQuestionIds(selected.stream().map(Question::getId).collect(Collectors.joining(",")));
            AssessmentAttempt savedAttempt = attemptRepository.save(created);
            Employee employee = attendance.getEmployee();
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("sessionCode", session.getSessionCode());
            details.put("trainingName", TrainingCatalog.displayName(session.getTrainingType(), session.getCustomTrainingName()));
            details.put("empNo", employee.getEmpNo());
            details.put("employeeName", employee.getName());
            details.put("attemptNumber", attemptNumber);
            details.put("questionCount", selected.size());
            auditService.recordAs(participantActor(employee), "ASSESSMENT_STARTED", AuditService.CATEGORY_ASSESSMENT,
                    "AssessmentAttempt", savedAttempt.getId(), employee.getEmpNo() + " – " + employee.getName(),
                    "Started assessment attempt " + attemptNumber + " for " + employee.getEmpNo() + " – "
                            + employee.getName() + " in session " + session.getSessionCode(),
                    details, null, null);
        } else {
            selected = loadInOrder(split(attempt.getQuestionIds()));
        }

        List<PublicDtos.PublicQuestionDto> questions = selected.stream()
                .map(q -> new PublicDtos.PublicQuestionDto(q.getId(), q.getQuestionText(), q.getOptionA(), q.getOptionB(), q.getOptionC(), q.getOptionD()))
                .toList();
        return new PublicDtos.AssessmentStartDto(attendance.getEmployee().getEmpNo(), attendance.getEmployee().getName(),
                TrainingCatalog.displayName(session.getTrainingType(), session.getCustomTrainingName()),
                questions.size(), TrainingCatalog.PASS_MARK, questions);
    }

    @Transactional
    public PublicDtos.AssessmentResultDto submitAssessment(String token, PublicDtos.SubmitAssessmentRequest request) {
        TrainingSession session = sessionByToken(token);
        String empNo = normalizeEmpNo(request.empNo());
        Attendance attendance = requireAttendance(session, empNo);
        AssessmentAttempt attempt = attemptRepository.findTopByAttendanceIdOrderByStartedAtDesc(attendance.getId())
                .orElseThrow(() -> ApiException.conflict("The assessment has not been started yet. Please start the assessment first."));
        if (attempt.getSubmittedAt() != null) {
            throw ApiException.conflict("This assessment has already been submitted. Only one attempt is allowed.");
        }
        List<Question> questions = loadInOrder(split(attempt.getQuestionIds()));
        if (request.answers() == null || request.answers().size() != questions.size()) {
            throw ApiException.badRequest("Exactly " + questions.size() + " answers are required.");
        }

        List<String> normalized = new ArrayList<>();
        for (int i = 0; i < questions.size(); i++) {
            String a = request.answers().get(i) == null ? "" : request.answers().get(i).trim().toUpperCase(Locale.ROOT);
            normalized.add(a.matches("[ABCD]") ? a : "");
        }

        int score = 0;
        for (int i = 0; i < questions.size(); i++) {
            if (!normalized.get(i).isEmpty() && normalized.get(i).equalsIgnoreCase(questions.get(i).getCorrectOption())) {
                score++;
            }
        }
        // Core rule: attendance is marked PRESENT only when the participant scores at least 7 out of 10.
        boolean passed = score >= TrainingCatalog.PASS_MARK;
        LocalDateTime now = LocalDateTime.now();
        String previousStatus = attendance.getStatus().name();
        Integer previousScore = attendance.getScore();
        Integer previousTotalQuestions = attendance.getTotalQuestions();
        LocalDateTime previousAttemptedAt = attendance.getAttemptedAt();

        attempt.setSelectedAnswers(String.join(",", normalized));
        attempt.setScore(score);
        attempt.setPassed(passed);
        attempt.setSubmittedAt(now);
        attemptRepository.save(attempt);

        attendance.setScore(score);
        attendance.setTotalQuestions(questions.size());
        attendance.setAttemptedAt(now);
        attendance.setStatus(passed ? AttendanceStatus.PRESENT : AttendanceStatus.ABSENT);
        attendanceRepository.save(attendance);

        Employee employee = attendance.getEmployee();
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("sessionCode", session.getSessionCode());
        details.put("trainingName", TrainingCatalog.displayName(session.getTrainingType(), session.getCustomTrainingName()));
        details.put("empNo", employee.getEmpNo());
        details.put("employeeName", employee.getName());
        details.put("attemptNumber", attempt.getAttemptNumber());
        details.put("score", score);
        details.put("totalQuestions", questions.size());
        details.put("passed", passed);
        details.put("status", attendance.getStatus().name());
        details.put("previousStatus", previousStatus);
        auditService.recordAs(participantActor(employee), "ASSESSMENT_SUBMITTED", AuditService.CATEGORY_ASSESSMENT,
                "AssessmentAttempt", attempt.getId(), employee.getEmpNo() + " – " + employee.getName(),
                "Submitted assessment for " + employee.getEmpNo() + " – " + employee.getName() + " in session "
                        + session.getSessionCode() + ": " + score + "/" + questions.size()
                        + (passed ? " (Passed)" : " (Not qualified)"),
                details, "ASSESSMENT_SUBMIT",
                new AuditSnapshots.AssessmentSubmitUndo(attempt.getId(), attendance.getId(), previousStatus,
                        previousScore, previousTotalQuestions, previousAttemptedAt));

        return buildResult(score, passed, attendance.getStatus(), questions, normalized);
    }

    @Transactional
    public PublicDtos.FeedbackThanksDto submitFeedback(String token, PublicDtos.FeedbackRequest request) {
        TrainingSession session = sessionByToken(token);
        String empNo = normalizeEmpNo(request.empNo());
        Attendance attendance = requireAttendance(session, empNo);
        if (feedbackRepository.existsByAttendanceId(attendance.getId())) {
            throw ApiException.conflict("You have already submitted feedback for this training session.");
        }
        Feedback feedback = new Feedback();
        feedback.setAttendance(attendance);
        feedback.setTrainerRating(request.trainerRating());
        feedback.setContentRating(request.contentRating());
        feedback.setDurationRating(request.durationRating());
        feedback.setFacilityRating(request.facilityRating());
        String remarks = request.remarks() == null ? "" : request.remarks().trim();
        feedback.setRemarks(remarks.isEmpty() ? null : remarks);
        feedback.setSubmittedAt(LocalDateTime.now());
        Feedback saved = feedbackRepository.save(feedback);
        boolean passed = attendance.getStatus() == AttendanceStatus.PRESENT;
        Employee employee = attendance.getEmployee();
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("sessionCode", session.getSessionCode());
        details.put("trainingName", TrainingCatalog.displayName(session.getTrainingType(), session.getCustomTrainingName()));
        details.put("empNo", employee.getEmpNo());
        details.put("employeeName", employee.getName());
        details.put("trainerRating", saved.getTrainerRating());
        details.put("contentRating", saved.getContentRating());
        details.put("durationRating", saved.getDurationRating());
        details.put("facilityRating", saved.getFacilityRating());
        auditService.recordAs(participantActor(employee), "FEEDBACK_SUBMITTED", AuditService.CATEGORY_FEEDBACK,
                "Feedback", saved.getId(), employee.getEmpNo() + " – " + employee.getName(),
                "Submitted training feedback for " + employee.getEmpNo() + " – " + employee.getName()
                        + " in session " + session.getSessionCode(),
                details, "FEEDBACK_SUBMIT",
                new AuditSnapshots.FeedbackDeleteUndo(saved.getId(), attendance.getId()));
        return new PublicDtos.FeedbackThanksDto("Thank you! Your feedback has been recorded.", attendance.getStatus().name(), passed);
    }

    private static String participantActor(Employee employee) {
        return "participant:" + employee.getEmpNo();
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private TrainingSession sessionByToken(String token) {
        if (token == null || token.isBlank()) {
            throw ApiException.notFound("This participant link is not valid.");
        }
        return sessionRepository.findByAccessToken(token.trim())
                .orElseThrow(() -> ApiException.notFound("This participant link is not valid. Please check the link shared by the F&S officer."));
    }

    private String normalizeEmpNo(String raw) {
        String empNo = raw == null ? "" : raw.trim();
        if (!empNo.matches("\\d{8}")) {
            throw ApiException.badRequest("Enter a valid 8-digit employee number.");
        }
        return empNo;
    }

    private Attendance requireAttendance(TrainingSession session, String empNo) {
        return attendanceRepository.findBySessionIdAndEmployeeEmpNo(session.getId(), empNo)
                .orElseThrow(() -> ApiException.notFound("Employee number " + empNo
                        + " is not on the attendance list for this training session. Please check the number or contact the F&S officer."));
    }

    private List<Question> loadInOrder(List<String> ids) {
        Map<String, Question> map = questionRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Question::getId, q -> q));
        List<Question> ordered = new ArrayList<>();
        for (String id : ids) {
            Question q = map.get(id);
            if (q == null) {
                throw ApiException.conflict("This attempt refers to a question that is no longer available. Please contact the F&S officer to reset the attempt.");
            }
            ordered.add(q);
        }
        return ordered;
    }

    private static List<String> split(String csv) {
        if (csv == null || csv.isEmpty()) {
            return List.of();
        }
        return Arrays.asList(csv.split(",", -1));
    }

    private static List<String> normalizeStoredAnswers(String stored, int size) {
        List<String> answers = new ArrayList<>();
        List<String> parts = split(stored);
        for (int i = 0; i < size; i++) {
            String a = i < parts.size() ? parts.get(i) : "";
            answers.add(a.matches("[ABCD]") ? a : "");
        }
        return answers;
    }

    private PublicDtos.AssessmentResultDto buildResult(int score, boolean passed, AttendanceStatus status,
                                                       List<Question> questions, List<String> answers) {
        List<PublicDtos.AnswerReviewDto> review = new ArrayList<>();
        for (int i = 0; i < questions.size(); i++) {
            Question q = questions.get(i);
            String selected = i < answers.size() && answers.get(i) != null ? answers.get(i) : "";
            boolean correct = !selected.isEmpty() && selected.equalsIgnoreCase(q.getCorrectOption());
            review.add(new PublicDtos.AnswerReviewDto(q.getId(), q.getQuestionText(),
                    List.of(q.getOptionA(), q.getOptionB(), q.getOptionC(), q.getOptionD()),
                    selected, q.getCorrectOption(), correct));
        }
        int total = questions.size();
        double percentage = total == 0 ? 0 : Math.round(score * 1000.0 / total) / 10.0;
        String message = passed
                ? "Passed! Attendance has been marked as Present."
                : "Not qualified. A minimum score of 7/10 is required to be marked Present.";
        return new PublicDtos.AssessmentResultDto(score, total, passed, percentage, status.name(), message, review);
    }
}
