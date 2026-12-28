package com.hpcl.fs.training.service;

import com.hpcl.fs.training.domain.AssessmentAttempt;
import com.hpcl.fs.training.domain.Attendance;
import com.hpcl.fs.training.domain.AttendanceStatus;
import com.hpcl.fs.training.domain.Employee;
import com.hpcl.fs.training.domain.Feedback;
import com.hpcl.fs.training.domain.SessionTrainer;
import com.hpcl.fs.training.domain.TrainingSession;
import com.hpcl.fs.training.domain.TrainingType;
import com.hpcl.fs.training.dto.FeedbackDtos;
import com.hpcl.fs.training.dto.SessionDtos;
import com.hpcl.fs.training.repository.AssessmentAttemptRepository;
import com.hpcl.fs.training.repository.AttendanceRepository;
import com.hpcl.fs.training.repository.EmployeeRepository;
import com.hpcl.fs.training.repository.FeedbackRepository;
import com.hpcl.fs.training.repository.QuestionRepository;
import com.hpcl.fs.training.repository.TrainingSessionRepository;
import com.hpcl.fs.training.repository.TrainingTypeRepository;
import com.hpcl.fs.training.service.report.Formats;
import com.hpcl.fs.training.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Training sessions: creation, editing, attendance list management and assessment window control. */
@Service
public class SessionService {

    private final TrainingSessionRepository sessionRepository;
    private final TrainingTypeRepository trainingTypeRepository;
    private final EmployeeRepository employeeRepository;
    private final AttendanceRepository attendanceRepository;
    private final AssessmentAttemptRepository attemptRepository;
    private final FeedbackRepository feedbackRepository;
    private final QuestionRepository questionRepository;
    private final NotificationService notificationService;
    private final AuditService auditService;

    public SessionService(TrainingSessionRepository sessionRepository,
                          TrainingTypeRepository trainingTypeRepository,
                          EmployeeRepository employeeRepository,
                          AttendanceRepository attendanceRepository,
                          AssessmentAttemptRepository attemptRepository,
                          FeedbackRepository feedbackRepository,
                          QuestionRepository questionRepository,
                          NotificationService notificationService,
                          AuditService auditService) {
        this.sessionRepository = sessionRepository;
        this.trainingTypeRepository = trainingTypeRepository;
        this.employeeRepository = employeeRepository;
        this.attendanceRepository = attendanceRepository;
        this.attemptRepository = attemptRepository;
        this.feedbackRepository = feedbackRepository;
        this.questionRepository = questionRepository;
        this.notificationService = notificationService;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<SessionDtos.SessionSummaryDto> list() {
        return sessionRepository.findAllByOrderByDateFromDescCreatedAtDesc().stream().map(this::toSummary).toList();
    }

    @Transactional(readOnly = true)
    public SessionDtos.SessionSummaryDto summary(String id) {
        return toSummary(requireSession(id));
    }

    @Transactional(readOnly = true)
    public SessionDtos.SessionDetailDto get(String id) {
        return toDetail(requireSession(id));
    }

    @Transactional
    public SessionDtos.SessionDetailDto create(SessionDtos.SessionRequest request, String username) {
        TrainingType type = requireType(request.trainingTypeId());
        if (!type.isActive()) {
            throw ApiException.badRequest("The selected training programme is inactive. Choose an active training name.");
        }
        String customName = resolveCustomName(type, request.customTrainingName());
        validateSchedule(request);
        String venue = resolveVenue(request.venue(), request.customVenue());

        TrainingSession session = new TrainingSession();
        session.setSessionCode(nextSessionCode(request.dateFrom().getYear()));
        session.setAccessToken(newAccessToken());
        session.setTrainingType(type);
        session.setCustomTrainingName(customName);
        session.setDateFrom(request.dateFrom());
        session.setDateTo(request.dateTo());
        session.setDuration(request.duration().trim());
        session.setTrainingHours(TrainingCatalog.DURATION_HOURS.get(request.duration().trim()));
        session.setVenue(venue);
        session.setAssessmentOpen(true);
        session.setCreatedBy(username);
        session.replaceTrainers(resolveTrainers(request.trainers(), session));

        Map<String, Employee> employees = resolveAttendees(request.attendees());
        session = sessionRepository.save(session);

        if (!employees.isEmpty()) {
            List<Attendance> rows = new ArrayList<>();
            for (Employee employee : employees.values()) {
                if (isTrainerEmployee(session, employee)) {
                    continue;
                }
                Attendance a = new Attendance();
                a.setSession(session);
                a.setEmployee(employee);
                a.setStatus(AttendanceStatus.AWAITING_ASSESSMENT);
                rows.add(a);
            }
            attendanceRepository.saveAll(rows);
            for (Employee employee : employees.values()) {
                if (!isTrainerEmployee(session, employee)) notificationService.assigned(session, employee);
            }
        }
        AuditSnapshots.SessionFull snapshot = auditService.snapshotSession(session);
        String trainingName = TrainingCatalog.displayName(session.getTrainingType(), session.getCustomTrainingName());
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("sessionCode", session.getSessionCode());
        details.put("trainingName", trainingName);
        details.put("dateFrom", session.getDateFrom().toString());
        details.put("dateTo", session.getDateTo().toString());
        details.put("venue", session.getVenue());
        details.put("attendeeCount", snapshot.attendance().size());
        auditService.record("SESSION_CREATED", AuditService.CATEGORY_SESSION, "TrainingSession", session.getId(),
                session.getSessionCode() + " – " + trainingName,
                "Created training session " + session.getSessionCode() + " (" + trainingName + ") with "
                        + snapshot.attendance().size() + " attendee(s)",
                details, "SESSION_CREATE", snapshot);
        return toDetail(session);
    }

    private boolean isTrainerEmployee(TrainingSession session, Employee employee) {
        if (employee == null) return false;
        return session.getTrainers().stream().anyMatch(t ->
                employee.getEmpNo().equals(t.getEmployeeNo()) ||
                employee.getName().equalsIgnoreCase(t.getTrainerName().trim()));
    }

    private void validateTrainerAttendeeConflicts(TrainingSession session, Map<String, Employee> employees) {
        for (Employee employee : employees.values()) {
            if (isTrainerEmployee(session, employee)) {
                throw ApiException.conflict("Employee " + employee.getEmpNo() + " - " + employee.getName()
                        + " is assigned as a trainer and cannot also be added as an attendee.");
            }
        }
    }

    @Transactional
    public SessionDtos.SessionDetailDto update(String id, SessionDtos.SessionRequest request) {
        TrainingSession session = requireSession(id);
        AuditSnapshots.SessionFull before = auditService.snapshotSession(session);
        TrainingType type = requireType(request.trainingTypeId());
        boolean typeChanged = !type.getId().equals(session.getTrainingType().getId());
        boolean attemptsStarted = attendanceRepository.findBySessionId(id).stream()
                .anyMatch(a -> attemptRepository.existsByAttendanceId(a.getId()));
        if (typeChanged && attemptsStarted) {
            throw ApiException.conflict("The training name cannot be changed because participants have already started the assessment. Dates, duration, venue and trainers can still be edited.");
        }
        if (typeChanged && !type.isActive()) {
            throw ApiException.badRequest("The selected training programme is inactive.");
        }
        String customName = resolveCustomName(type, request.customTrainingName());
        validateSchedule(request);
        String venue = resolveVenue(request.venue(), request.customVenue());

        session.setTrainingType(type);
        session.setCustomTrainingName(customName);
        session.setDateFrom(request.dateFrom());
        session.setDateTo(request.dateTo());
        session.setDuration(request.duration().trim());
        session.setTrainingHours(TrainingCatalog.DURATION_HOURS.get(request.duration().trim()));
        session.setVenue(venue);
        session.replaceTrainers(resolveTrainers(request.trainers(), session));
        Map<String, Employee> attendees = new HashMap<>();
        for (Attendance attendance : attendanceRepository.findBySessionId(id)) {
            attendees.put(attendance.getEmployee().getEmpNo(), attendance.getEmployee());
        }
        validateTrainerAttendeeConflicts(session, attendees);
        sessionRepository.save(session);
        for (Employee employee : attendees.values()) notificationService.updated(session, employee);
        String trainingName = TrainingCatalog.displayName(session.getTrainingType(), session.getCustomTrainingName());
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("sessionCode", session.getSessionCode());
        details.put("trainingName", trainingName);
        details.put("dateFrom", session.getDateFrom().toString());
        details.put("dateTo", session.getDateTo().toString());
        details.put("duration", session.getDuration());
        details.put("venue", session.getVenue());
        details.put("trainerCount", session.getTrainers().size());
        auditService.record("SESSION_UPDATED", AuditService.CATEGORY_SESSION, "TrainingSession", session.getId(),
                session.getSessionCode() + " – " + trainingName,
                "Updated training session " + session.getSessionCode() + " (" + trainingName + ")",
                details, "SESSION_UPDATE", before);
        return toDetail(session);
    }

    @Transactional
    public void delete(String id) {
        TrainingSession session = requireSession(id);
        AuditSnapshots.SessionFull snapshot = auditService.snapshotSession(session);
        String sessionCode = session.getSessionCode();
        String trainingName = TrainingCatalog.displayName(session.getTrainingType(), session.getCustomTrainingName());
        List<Attendance> attendance = attendanceRepository.findBySessionId(id);
        List<String> attendanceIds = attendance.stream().map(Attendance::getId).toList();
        if (!attendanceIds.isEmpty()) {
            attemptRepository.deleteByAttendanceIdIn(attendanceIds);
            feedbackRepository.deleteByAttendanceIdIn(attendanceIds);
            attemptRepository.flush();
            feedbackRepository.flush();
            attendanceRepository.deleteAll(attendance);
            attendanceRepository.flush();
        }
        sessionRepository.delete(session);
        sessionRepository.flush();
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("sessionCode", sessionCode);
        details.put("trainingName", trainingName);
        details.put("attendeeCount", snapshot.attendance().size());
        details.put("attemptCount", snapshot.attempts().size());
        details.put("feedbackCount", snapshot.feedback().size());
        auditService.record("SESSION_DELETED", AuditService.CATEGORY_SESSION, "TrainingSession", id,
                sessionCode + " – " + trainingName,
                "Deleted training session " + sessionCode + " (" + trainingName + ") and its attendance records",
                details, "SESSION_DELETE", snapshot);
    }

    @Transactional
    public SessionDtos.SessionDetailDto setAssessmentOpen(String id, boolean open) {
        TrainingSession session = requireSession(id);
        boolean previous = session.isAssessmentOpen();
        if (previous == open) {
            return toDetail(session);
        }
        session.setAssessmentOpen(open);
        sessionRepository.save(session);
        String trainingName = TrainingCatalog.displayName(session.getTrainingType(), session.getCustomTrainingName());
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("sessionCode", session.getSessionCode());
        details.put("trainingName", trainingName);
        details.put("from", previous);
        details.put("to", open);
        auditService.record(open ? "ASSESSMENT_WINDOW_OPENED" : "ASSESSMENT_WINDOW_CLOSED", AuditService.CATEGORY_SESSION,
                "TrainingSession", session.getId(), session.getSessionCode() + " – " + trainingName,
                (open ? "Opened" : "Closed") + " the assessment window for session " + session.getSessionCode(),
                details, "SESSION_ASSESSMENT_OPEN",
                new AuditSnapshots.SessionAssessmentOpenUndo(session.getId(), previous));
        return toDetail(session);
    }

    @Transactional
    public SessionDtos.AddAttendanceResult addAttendance(String id, List<String> rawEmpNos) {
        TrainingSession session = requireSession(id);
        Set<String> requested = new LinkedHashSet<>();
        if (rawEmpNos != null) {
            for (String raw : rawEmpNos) {
                String no = cleanEmpNo(raw);
                if (!no.isEmpty()) {
                    requested.add(no);
                }
            }
        }
        if (requested.isEmpty()) {
            throw ApiException.badRequest("Enter at least one employee number.");
        }
        if (requested.size() > 500) {
            throw ApiException.badRequest("Add at most 500 employees at a time.");
        }

        Map<String, Attendance> existing = new HashMap<>();
        for (Attendance a : attendanceRepository.findBySessionId(id)) {
            existing.put(a.getEmployee().getEmpNo(), a);
        }

        int added = 0;
        List<String> skipped = new ArrayList<>();
        List<Attendance> toSave = new ArrayList<>();
        for (String empNo : requested) {
            if (existing.containsKey(empNo)) {
                skipped.add(empNo + " – already on the attendance list");
                continue;
            }
            if (!empNo.matches("\\d{8}")) {
                skipped.add(empNo + " – employee number must be 8 digits");
                continue;
            }
            Employee employee = employeeRepository.findByEmpNo(empNo).orElse(null);
            if (employee == null) {
                skipped.add(empNo + " – not found in the employee master");
                continue;
            }
            if (!employee.isActive()) {
                skipped.add(empNo + " – employee record is inactive");
                continue;
            }
            if (isTrainerEmployee(session, employee)) {
                skipped.add(empNo + " – assigned as a trainer and cannot also be an attendee");
                continue;
            }
            Attendance a = new Attendance();
            a.setSession(session);
            a.setEmployee(employee);
            a.setStatus(AttendanceStatus.AWAITING_ASSESSMENT);
            toSave.add(a);
            added++;
        }
        if (!toSave.isEmpty()) {
            attendanceRepository.saveAll(toSave);
            attendanceRepository.flush();
            for (Attendance attendance : toSave) notificationService.assigned(session, attendance.getEmployee());
            List<String> attendanceIds = toSave.stream().map(Attendance::getId).toList();
            List<String> addedEmpNos = toSave.stream().map(a -> a.getEmployee().getEmpNo()).toList();
            String trainingName = TrainingCatalog.displayName(session.getTrainingType(), session.getCustomTrainingName());
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("sessionCode", session.getSessionCode());
            details.put("trainingName", trainingName);
            details.put("addedEmpNos", addedEmpNos);
            details.put("added", added);
            details.put("skipped", skipped.size());
            auditService.record("ATTENDEES_ADDED", AuditService.CATEGORY_ATTENDANCE, "TrainingSession", session.getId(),
                    session.getSessionCode() + " – " + trainingName,
                    "Added " + added + " attendee(s) to session " + session.getSessionCode() + " (" + trainingName + ")",
                    details, "ATTENDANCE_ADD", new AuditSnapshots.AttendanceAddUndo(attendanceIds));
        }
        return new SessionDtos.AddAttendanceResult(added, skipped.size(), skipped, toDetail(session));
    }

    @Transactional
    public SessionDtos.SessionDetailDto removeAttendance(String sessionId, String attendanceId) {
        Attendance attendance = attendanceRepository.findById(attendanceId)
                .orElseThrow(() -> ApiException.notFound("Attendee record not found."));
        if (!attendance.getSession().getId().equals(sessionId)) {
            throw ApiException.notFound("Attendee record not found for this training session.");
        }
        TrainingSession session = attendance.getSession();
        Employee removedEmployee = attendance.getEmployee();
        AuditSnapshots.AttendanceFull snapshot = auditService.snapshotAttendance(attendance);
        attemptRepository.deleteByAttendanceId(attendanceId);
        feedbackRepository.deleteByAttendanceId(attendanceId);
        attemptRepository.flush();
        feedbackRepository.flush();
        attendanceRepository.delete(attendance);
        attendanceRepository.flush();
        notificationService.removed(session, removedEmployee);
        String trainingName = TrainingCatalog.displayName(session.getTrainingType(), session.getCustomTrainingName());
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("sessionCode", session.getSessionCode());
        details.put("trainingName", trainingName);
        details.put("empNo", removedEmployee.getEmpNo());
        details.put("employeeName", removedEmployee.getName());
        details.put("attemptCount", snapshot.attempts().size());
        details.put("feedbackCount", snapshot.feedback().size());
        auditService.record("ATTENDEE_REMOVED", AuditService.CATEGORY_ATTENDANCE, "TrainingSession", session.getId(),
                removedEmployee.getEmpNo() + " – " + removedEmployee.getName(),
                "Removed " + removedEmployee.getEmpNo() + " – " + removedEmployee.getName()
                        + " from session " + session.getSessionCode(),
                details, "ATTENDANCE_REMOVE", snapshot);
        return toDetail(requireSession(sessionId));
    }

    /** Opens a further retake opportunity without deleting retained attempt history. */
    @Transactional
    public SessionDtos.SessionDetailDto resetAttempt(String sessionId, String attendanceId) {
        Attendance attendance = attendanceRepository.findById(attendanceId)
                .orElseThrow(() -> ApiException.notFound("Attendee record not found."));
        if (!attendance.getSession().getId().equals(sessionId)) {
            throw ApiException.notFound("Attendee record not found for this training session.");
        }
        AuditSnapshots.AttendanceState previous = auditService.snapshotAttendance(attendance).attendance();
        attendance.setStatus(AttendanceStatus.AWAITING_ASSESSMENT);
        attendance.setScore(null);
        attendance.setTotalQuestions(null);
        attendance.setAttemptedAt(null);
        attendanceRepository.save(attendance);
        TrainingSession session = attendance.getSession();
        Employee employee = attendance.getEmployee();
        String trainingName = TrainingCatalog.displayName(session.getTrainingType(), session.getCustomTrainingName());
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("sessionCode", session.getSessionCode());
        details.put("trainingName", trainingName);
        details.put("empNo", employee.getEmpNo());
        details.put("employeeName", employee.getName());
        details.put("previousStatus", previous.status());
        details.put("previousScore", previous.score());
        auditService.record("ATTEMPT_RESET", AuditService.CATEGORY_ASSESSMENT, "Attendance", attendance.getId(),
                employee.getEmpNo() + " – " + employee.getName(),
                "Reset assessment attempt for " + employee.getEmpNo() + " – " + employee.getName()
                        + " in session " + session.getSessionCode(),
                details, "ATTEMPT_RESET", new AuditSnapshots.AttendanceResetUndo(previous));
        return toDetail(requireSession(sessionId));
    }

    // ------------------------------------------------------------------
    // Validation / resolution helpers
    // ------------------------------------------------------------------

    private void validateSchedule(SessionDtos.SessionRequest request) {
        if (request.dateTo().isBefore(request.dateFrom())) {
            throw ApiException.badRequest("'To Date' cannot be earlier than 'From Date'.");
        }
        if (request.dateFrom().getYear() < 2000 || request.dateFrom().getYear() > 2100) {
            throw ApiException.badRequest("Enter a valid training year.");
        }
        if (request.duration() == null || !TrainingCatalog.DURATION_HOURS.containsKey(request.duration().trim())) {
            throw ApiException.badRequest("Choose a valid duration from the list.");
        }
        if (request.dateTo().isAfter(request.dateFrom().plusDays(60))) {
            throw ApiException.badRequest("A single training session cannot span more than 60 days.");
        }
    }

    private String resolveCustomName(TrainingType type, String customTrainingName) {
        if (!type.isOther()) {
            return null;
        }
        String name = clean(customTrainingName);
        if (name.isEmpty()) {
            throw ApiException.badRequest("Enter the name of the training when 'Other training' is selected.");
        }
        if (name.length() > 160) {
            throw ApiException.badRequest("Training name can be at most 160 characters.");
        }
        return name;
    }

    private String resolveVenue(String venue, String customVenue) {
        String v = clean(venue);
        if (v.equalsIgnoreCase(TrainingCatalog.OTHER_VENUE)) {
            String custom = clean(customVenue);
            if (custom.isEmpty()) {
                throw ApiException.badRequest("Enter the venue name when 'Other' is selected as the training venue.");
            }
            if (custom.length() > 160) {
                throw ApiException.badRequest("Venue can be at most 160 characters.");
            }
            return custom;
        }
        String match = TrainingCatalog.VENUES.stream().filter(x -> x.equals(v)).findFirst()
                .orElseThrow(() -> ApiException.badRequest("Choose a valid training venue from the list."));
        return match;
    }

    private List<SessionTrainer> resolveTrainers(List<SessionDtos.TrainerDto> trainers, TrainingSession session) {
        if (trainers == null || trainers.isEmpty()) {
            throw ApiException.badRequest("Add at least one trainer.");
        }
        if (trainers.size() > 10) {
            throw ApiException.badRequest("A session can have at most 10 trainers.");
        }
        List<SessionTrainer> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int order = 0;
        for (SessionDtos.TrainerDto t : trainers) {
            if (t == null) {
                continue;
            }
            String empNo = cleanEmpNo(t.employeeNo());
            String name = clean(t.name());
            if (empNo.isEmpty() && name.isEmpty()) {
                continue;
            }
            String key;
            if (!empNo.isEmpty()) {
                Employee employee = employeeRepository.findByEmpNo(empNo)
                        .orElseThrow(() -> ApiException.badRequest("Trainer employee number " + empNo + " was not found in the employee master."));
                name = employee.getName();
                key = "EMP:" + empNo;
                if (!seen.add(key)) {
                    continue;
                }
            } else {
                if (name.length() > 160) {
                    throw ApiException.badRequest("Trainer name can be at most 160 characters.");
                }
                key = "NAME:" + name.toLowerCase(Locale.ROOT);
                if (!seen.add(key)) {
                    continue;
                }
            }
            result.add(SessionTrainer.of(session, name, empNo.isEmpty() ? null : empNo, order++));
        }
        if (result.isEmpty()) {
            throw ApiException.badRequest("Add at least one trainer (search an employee or type a trainer name).");
        }
        return result;
    }

    private Map<String, Employee> resolveAttendees(List<String> rawEmpNos) {
        Map<String, Employee> result = new LinkedHashMap<>();
        if (rawEmpNos == null) {
            return result;
        }
        List<String> empNos = rawEmpNos.stream().map(SessionService::cleanEmpNo).filter(s -> !s.isEmpty()).distinct().toList();
        if (empNos.isEmpty()) {
            return result;
        }
        if (empNos.size() > 1000) {
            throw ApiException.badRequest("Add at most 1000 employees at a time.");
        }
        List<String> malformed = empNos.stream().filter(n -> !n.matches("\\d{8}")).toList();
        if (!malformed.isEmpty()) {
            throw ApiException.badRequest("Employee number must be 8 digits: " + String.join(", ", malformed));
        }
        Map<String, Employee> found = new HashMap<>();
        for (Employee e : employeeRepository.findByEmpNoIn(empNos)) {
            found.put(e.getEmpNo(), e);
        }
        List<String> missing = empNos.stream().filter(n -> !found.containsKey(n)).toList();
        if (!missing.isEmpty()) {
            throw ApiException.badRequest("Employee number(s) not found in the employee master: " + String.join(", ", missing));
        }
        for (String no : empNos) {
            result.put(no, found.get(no));
        }
        return result;
    }

    private TrainingSession requireSession(String id) {
        return sessionRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Training session not found."));
    }

    private TrainingType requireType(String id) {
        if (id == null || id.isBlank()) {
            throw ApiException.badRequest("Training name is required.");
        }
        return trainingTypeRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("The selected training type was not found."));
    }

    private String nextSessionCode(int year) {
        String prefix = "FST-" + year + "-";
        int max = sessionRepository.findBySessionCodeStartingWith(prefix).stream()
                .mapToInt(s -> {
                    try {
                        return Integer.parseInt(s.getSessionCode().substring(prefix.length()));
                    } catch (RuntimeException ex) {
                        return 0;
                    }
                }).max().orElse(0);
        return prefix + String.format("%03d", max + 1);
    }

    private String newAccessToken() {
        String token;
        do {
            token = UUID.randomUUID().toString().replace("-", "");
        } while (sessionRepository.existsByAccessToken(token));
        return token;
    }

    private static String cleanEmpNo(String value) {
        return value == null ? "" : value.trim();
    }

    private static String clean(String value) {
        return value == null ? "" : value.trim();
    }

    // ------------------------------------------------------------------
    // Mapping helpers
    // ------------------------------------------------------------------

    private List<String> trainerNames(TrainingSession s) {
        return s.getTrainers().stream().map(SessionTrainer::getTrainerName).toList();
    }

    private SessionDtos.SessionSummaryDto toSummary(TrainingSession s) {
        List<Attendance> attendance = attendanceRepository.findBySessionId(s.getId());
        int present = 0;
        int awaiting = 0;
        int absent = 0;
        List<String> attendanceIds = new ArrayList<>();
        for (Attendance a : attendance) {
            attendanceIds.add(a.getId());
            switch (a.getStatus()) {
                case PRESENT -> present++;
                case AWAITING_ASSESSMENT -> awaiting++;
                case ABSENT -> absent++;
            }
        }
        int feedbackCount = attendanceIds.isEmpty() ? 0 : (int) feedbackRepository.countByAttendanceIdIn(attendanceIds);
        int bankCount = (int) questionRepository.countByTrainingTypeIdAndActiveTrue(s.getTrainingType().getId());
        return new SessionDtos.SessionSummaryDto(
                s.getId(), s.getSessionCode(), s.getTrainingType().getId(),
                TrainingCatalog.displayName(s.getTrainingType(), s.getCustomTrainingName()),
                s.getTrainingType().isOther(),
                s.getDateFrom(), s.getDateTo(), s.getDuration(), s.getTrainingHours(), s.getVenue(),
                trainerNames(s), attendance.size(), present, awaiting, absent,
                s.isAssessmentOpen(), bankCount >= TrainingCatalog.QUESTIONS_PER_TEST, bankCount, feedbackCount);
    }

    private SessionDtos.SessionDetailDto toDetail(TrainingSession s) {
        List<Attendance> attendance = attendanceRepository.findBySessionId(s.getId());
        attendance.sort(Comparator.comparing(a -> a.getEmployee().getEmpNo()));

        List<String> attendanceIds = attendance.stream().map(Attendance::getId).toList();
        Map<String, List<AssessmentAttempt>> attemptHistory = new HashMap<>();
        Map<String, Feedback> feedbacks = new HashMap<>();
        if (!attendanceIds.isEmpty()) {
            for (AssessmentAttempt attempt : attemptRepository.findByAttendanceIdIn(attendanceIds)) {
                attemptHistory.computeIfAbsent(attempt.getAttendance().getId(), k -> new ArrayList<>()).add(attempt);
            }
            for (List<AssessmentAttempt> history : attemptHistory.values()) {
                history.sort(Comparator.comparingInt(AssessmentAttempt::getAttemptNumber));
            }
            for (Feedback feedback : feedbackRepository.findByAttendanceIdIn(attendanceIds)) {
                feedbacks.put(feedback.getAttendance().getId(), feedback);
            }
        }

        int present = 0;
        int awaiting = 0;
        int absent = 0;
        List<SessionDtos.AttendanceDto> attendanceDtos = new ArrayList<>();
        for (Attendance a : attendance) {
            Employee e = a.getEmployee();
            List<AssessmentAttempt> history = attemptHistory.getOrDefault(a.getId(), List.of());
            AssessmentAttempt attempt = history.isEmpty() ? null : history.get(history.size() - 1);
            List<SessionDtos.AttemptHistoryDto> historyDtos = history.stream()
                    .map(at -> new SessionDtos.AttemptHistoryDto(at.getAttemptNumber(), at.getScore() == null ? 0 : at.getScore(),
                            at.getSubmittedAt() == null ? null : TrainingCatalog.QUESTIONS_PER_TEST,
                            Boolean.TRUE.equals(at.getPassed()), at.getStartedAt(), at.getSubmittedAt()))
                    .toList();
            Feedback feedback = feedbacks.get(a.getId());
            switch (a.getStatus()) {
                case PRESENT -> present++;
                case AWAITING_ASSESSMENT -> awaiting++;
                case ABSENT -> absent++;
            }
            attendanceDtos.add(new SessionDtos.AttendanceDto(
                    a.getId(), e.getEmpNo(), e.getName(), e.getDesignation(), e.getGrade(), e.getDepartment(),
                    e.getSection(), e.getGender(), e.getEmail(), a.getStatus().name(), a.getScore(), a.getTotalQuestions(),
                    a.getAttemptedAt(),
                    attempt != null && attempt.getSubmittedAt() != null,
                    feedback != null,
                    historyDtos));
        }

        List<FeedbackDtos.FeedbackDto> feedbackDtos = feedbacks.values().stream()
                .sorted(Comparator.comparing(Feedback::getSubmittedAt).reversed())
                .map(f -> toFeedbackDto(f, f.getAttendance().getEmployee()))
                .toList();
        SessionDtos.FeedbackSummaryDto feedbackSummary = summarize(feedbacks.values());

        TrainingType type = s.getTrainingType();
        int bankCount = (int) questionRepository.countByTrainingTypeIdAndActiveTrue(type.getId());
        return new SessionDtos.SessionDetailDto(
                s.getId(), s.getSessionCode(), s.getAccessToken(), type.getId(), type.getName(), s.getCustomTrainingName(),
                TrainingCatalog.displayName(type, s.getCustomTrainingName()), type.isOther(), type.getFrequencyMonths(),
                type.isRecurringReport(), s.getDateFrom(), s.getDateTo(), s.getDuration(), s.getTrainingHours(), s.getVenue(),
                s.isAssessmentOpen(), bankCount >= TrainingCatalog.QUESTIONS_PER_TEST, bankCount,
                TrainingCatalog.QUESTIONS_PER_TEST,
                s.getTrainers().stream().map(t -> new SessionDtos.TrainerDto(t.getEmployeeNo(), t.getTrainerName())).toList(),
                attendanceDtos, feedbackDtos, feedbackSummary,
                attendance.size(), present, awaiting, absent, feedbackDtos.size(),
                s.getCreatedBy(), s.getCreatedAt());
    }

    static FeedbackDtos.FeedbackDto toFeedbackDto(Feedback f, Employee e) {
        return new FeedbackDtos.FeedbackDto(
                f.getId(), e.getEmpNo(), e.getName(), e.getDesignation(), e.getDepartment(),
                f.getTrainerRating(), f.getContentRating(), f.getDurationRating(), f.getFacilityRating(),
                f.getRemarks() == null ? "" : f.getRemarks(), f.getSubmittedAt());
    }

    static SessionDtos.FeedbackSummaryDto summarize(java.util.Collection<Feedback> feedbacks) {
        int n = feedbacks.size();
        if (n == 0) {
            return new SessionDtos.FeedbackSummaryDto(0, 0, 0, 0, 0, 0);
        }
        double trainer = 0;
        double content = 0;
        double duration = 0;
        double facility = 0;
        for (Feedback f : feedbacks) {
            trainer += f.getTrainerRating();
            content += f.getContentRating();
            duration += f.getDurationRating();
            facility += f.getFacilityRating();
        }
        trainer = round2(trainer / n);
        content = round2(content / n);
        duration = round2(duration / n);
        facility = round2(facility / n);
        double overall = round2((trainer + content + duration + facility) / 4.0);
        return new SessionDtos.FeedbackSummaryDto(n, trainer, content, duration, facility, overall);
    }

    static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
