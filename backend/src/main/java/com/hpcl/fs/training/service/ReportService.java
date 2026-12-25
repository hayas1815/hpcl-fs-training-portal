package com.hpcl.fs.training.service;

import com.hpcl.fs.training.domain.Attendance;
import com.hpcl.fs.training.domain.AttendanceStatus;
import com.hpcl.fs.training.domain.Employee;
import com.hpcl.fs.training.domain.Feedback;
import com.hpcl.fs.training.domain.SessionTrainer;
import com.hpcl.fs.training.domain.TrainingSession;
import com.hpcl.fs.training.domain.TrainingType;
import com.hpcl.fs.training.repository.AttendanceRepository;
import com.hpcl.fs.training.repository.EmployeeRepository;
import com.hpcl.fs.training.repository.FeedbackRepository;
import com.hpcl.fs.training.repository.TrainingSessionRepository;
import com.hpcl.fs.training.repository.TrainingTypeRepository;
import com.hpcl.fs.training.service.report.Formats;
import com.hpcl.fs.training.service.report.ReportTable;
import com.hpcl.fs.training.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Builds the six reports required by the F&S Training Application.
 * Each method returns a ReportTable that is previewed as JSON or written to Excel / PDF by the writers.
 */
@Service
public class ReportService {

    private final EmployeeRepository employeeRepository;
    private final TrainingTypeRepository trainingTypeRepository;
    private final TrainingSessionRepository sessionRepository;
    private final AttendanceRepository attendanceRepository;
    private final FeedbackRepository feedbackRepository;
    private final ComplianceService complianceService;

    public ReportService(EmployeeRepository employeeRepository,
                         TrainingTypeRepository trainingTypeRepository,
                         TrainingSessionRepository sessionRepository,
                         AttendanceRepository attendanceRepository,
                         FeedbackRepository feedbackRepository,
                         ComplianceService complianceService) {
        this.employeeRepository = employeeRepository;
        this.trainingTypeRepository = trainingTypeRepository;
        this.sessionRepository = sessionRepository;
        this.attendanceRepository = attendanceRepository;
        this.feedbackRepository = feedbackRepository;
        this.complianceService = complianceService;
    }

    // ------------------------------------------------------------------
    // 1. Employee-wise Training Record
    // ------------------------------------------------------------------
    @Transactional(readOnly = true)
    public ReportTable employeeWiseTrainingRecord(String empNo, LocalDate from, LocalDate to) {
        validateRange(from, to);
        String no = empNo == null ? "" : empNo.trim();
        if (no.isEmpty()) {
            throw ApiException.badRequest("Select an employee.");
        }
        Employee e = employeeRepository.findByEmpNo(no)
                .orElseThrow(() -> ApiException.notFound("Employee number " + no + " was not found in the employee master."));
        List<Attendance> records = attendanceRepository.findForEmployeeReport(e.getEmpNo(), AttendanceStatus.PRESENT, from, to);

        ReportTable t = new ReportTable()
                .title("EMPLOYEE-WISE TRAINING RECORD")
                .subtitle("Period: " + Formats.date(from) + " to " + Formats.date(to))
                .file("Employee_Training_Record_" + e.getEmpNo() + "_" + Formats.fileDate(to), "Employee Training")
                .columns("Sl. No.", "Training Name", "From Date", "To Date", "Duration", "Venue", "Trainer(s)");
        t.info("Employee Number: " + e.getEmpNo() + "     Employee Name: " + e.getName());
        t.info("Designation: " + e.getDesignation() + "     Grade: " + e.getGrade() + "     Gender: " + e.getGender());
        t.info("Department: " + e.getDepartment() + "     Section: " + e.getSection());
        t.info("Employee Email ID: " + e.getEmail());

        int sl = 1;
        int totalHours = 0;
        for (Attendance a : records) {
            TrainingSession s = a.getSession();
            totalHours += s.getTrainingHours();
            t.row(String.valueOf(sl++),
                    TrainingCatalog.displayName(s.getTrainingType(), s.getCustomTrainingName()),
                    Formats.date(s.getDateFrom()),
                    Formats.date(s.getDateTo()),
                    s.getDuration(),
                    s.getVenue(),
                    trainerNames(s));
        }
        t.footer("Total Trainings Attended: " + records.size() + "     Total Training Hours: " + totalHours
                + (records.isEmpty() ? "     No training recorded as Present in the selected period." : ""));
        return t;
    }

    // ------------------------------------------------------------------
    // 2. Training Name-wise Training Record
    // ------------------------------------------------------------------
    @Transactional(readOnly = true)
    public ReportTable trainingNameWiseRecord(String trainingTypeId, LocalDate from, LocalDate to) {
        validateRange(from, to);
        TrainingType type = requireType(trainingTypeId);
        // All PRESENT records for this programme up to the end date (used for Last Training Date).
        List<Attendance> records = attendanceRepository.findForTrainingReport(type.getId(), AttendanceStatus.PRESENT, to);

        Map<String, LocalDate> lastByEmployee = new HashMap<>();
        Map<String, Employee> trainedInPeriod = new LinkedHashMap<>();
        for (Attendance a : records) {
            Employee e = a.getEmployee();
            LocalDate d = a.getSession().getDateFrom();
            lastByEmployee.merge(e.getId(), d, (d1, d2) -> d1.isAfter(d2) ? d1 : d2);
            if (!d.isBefore(from) && !d.isAfter(to)) {
                trainedInPeriod.putIfAbsent(e.getId(), e);
            }
        }
        List<Employee> employees = new ArrayList<>(trainedInPeriod.values());
        employees.sort(Comparator.comparing(Employee::getEmpNo));

        ReportTable t = new ReportTable()
                .title("TRAINING NAME-WISE TRAINING RECORD")
                .subtitle("Period: " + Formats.date(from) + " to " + Formats.date(to))
                .file("Training_Record_" + filePart(type.getName()) + "_" + Formats.fileDate(to), "Training Record")
                .columns("Sl. No.", "Employee Number", "Employee Name", "Designation", "Grade", "Gender",
                        "Department", "Section", "Employee Email ID", "Last Training Date");
        t.info("Training Name: " + type.getName());
        t.info("Employees trained in the selected period: " + employees.size());
        t.info("Last Training Date = most recent date (on or before " + Formats.date(to) + ") on which the employee attended this training and scored 7/10 or above.");

        int sl = 1;
        for (Employee e : employees) {
            t.row(String.valueOf(sl++), e.getEmpNo(), e.getName(), e.getDesignation(), e.getGrade(), e.getGender(),
                    e.getDepartment(), e.getSection(), e.getEmail(), Formats.date(lastByEmployee.get(e.getId())));
        }
        t.footer("Total Employees Trained: " + employees.size());
        return t;
    }

    // ------------------------------------------------------------------
    // 3. Pending List (as on a selected date, based on frequency)
    // ------------------------------------------------------------------
    @Transactional(readOnly = true)
    public ReportTable pendingList(LocalDate asOnDate, String trainingTypeId, String department) {
        LocalDate asOn = asOnDate == null ? LocalDate.now() : asOnDate;
        List<TrainingType> types;
        if (trainingTypeId != null && !trainingTypeId.isBlank()) {
            TrainingType type = requireType(trainingTypeId.trim());
            if (type.getFrequencyMonths() == null) {
                throw ApiException.badRequest("A pending list cannot be generated for \"" + type.getName()
                        + "\" because no training frequency (validity period) is defined for it.");
            }
            types = List.of(type);
        } else {
            types = trainingTypeRepository.findByRecurringReportTrueAndActiveTrueOrderBySortOrderAsc();
        }
        String dept = department == null ? "" : department.trim();
        List<Employee> employees = employeeRepository.findByActiveTrueOrderByDepartmentAscEmpNoAsc().stream()
                .filter(e -> dept.isEmpty() || e.getDepartment().equalsIgnoreCase(dept))
                .toList();

        ReportTable t = new ReportTable()
                .title("PENDING LIST OF EMPLOYEES")
                .subtitle("As on: " + Formats.date(asOn))
                .file("Pending_List_" + Formats.fileDate(asOn), "Pending List")
                .wideText(true)
                .columns("Sl. No.", "Training Name", "Employee Number", "Employee Name", "Designation", "Grade", "Gender",
                        "Department", "Section", "Employee Email ID", "RO Name", "RO Email ID",
                        "Last Training Date", "Training Due Date", "Status");
        t.info("Programme(s): " + (types.isEmpty() ? "No recurring programme configured"
                : types.stream().map(TrainingType::getName).collect(Collectors.joining("; "))));
        t.info("Department: " + (dept.isEmpty() ? "All departments" : dept) + "     Employees considered: " + employees.size());
        t.info("Pending = never trained, or the last training date + validity period (frequency) falls on or before " + Formats.date(asOn) + ".");
        t.info("Each recurring programme is evaluated for its target population: all active employees, or only the departments the programme applies to.");

        int sl = 1;
        int records = 0;
        for (TrainingType type : types) {
            Integer freq = type.getFrequencyMonths();
            List<String> applicable = TrainingTypeService.splitDepartments(type.getApplicableDepartments());
            Map<String, LocalDate> lastDates = complianceService.lastTrainingDates(type.getId(), asOn);
            for (Employee e : employees) {
                if (!applicable.isEmpty() && applicable.stream().noneMatch(d -> d.equalsIgnoreCase(e.getDepartment()))) {
                    continue;
                }
                LocalDate last = lastDates.get(e.getId());
                if (!ComplianceService.isPending(last, freq, asOn)) {
                    continue;
                }
                LocalDate due = ComplianceService.dueDate(last, freq);
                String status;
                if (last == null) {
                    status = "Never trained";
                } else {
                    long days = Math.max(0, ChronoUnit.DAYS.between(due, asOn));
                    status = days == 0 ? "Due today" : "Overdue by " + days + (days == 1 ? " day" : " days");
                }
                t.row(String.valueOf(sl++), type.getName(), e.getEmpNo(), e.getName(), e.getDesignation(), e.getGrade(),
                        e.getGender(), e.getDepartment(), e.getSection(), e.getEmail(), nullToEmpty(e.getRoName()),
                        nullToEmpty(e.getRoEmail()), last == null ? "Never" : Formats.date(last),
                        due == null ? "-" : Formats.date(due), status);
                records++;
            }
        }
        t.footer("Total Pending Records: " + records + " (as on " + Formats.date(asOn) + ")");
        return t;
    }

    // ------------------------------------------------------------------
    // 4. Training Summary (selected duration)
    // ------------------------------------------------------------------
    @Transactional(readOnly = true)
    public ReportTable trainingSummary(LocalDate from, LocalDate to) {
        validateRange(from, to);
        List<TrainingSession> sessions = sessionRepository.findInRange(from, to);
        List<String> sessionIds = sessions.stream().map(TrainingSession::getId).toList();
        Map<String, List<Attendance>> attendanceBySession = new HashMap<>();
        if (!sessionIds.isEmpty()) {
            for (Attendance a : attendanceRepository.findBySessionIdIn(sessionIds)) {
                attendanceBySession.computeIfAbsent(a.getSession().getId(), k -> new ArrayList<>()).add(a);
            }
        }

        // Training name -> sessions (alphabetical order for stable reports)
        Map<String, List<TrainingSession>> grouped = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (TrainingSession s : sessions) {
            grouped.computeIfAbsent(TrainingCatalog.displayName(s.getTrainingType(), s.getCustomTrainingName()), k -> new ArrayList<>()).add(s);
        }

        ReportTable t = new ReportTable()
                .title("TRAINING SUMMARY")
                .subtitle("Period: " + Formats.date(from) + " to " + Formats.date(to))
                .file("Training_Summary_" + Formats.fileDate(from) + "_" + Formats.fileDate(to), "Training Summary")
                .columns("Sl. No.", "Training Name", "Number of Sessions", "No. of Employees Trained", "Training Hours");
        t.info("Sessions whose From Date falls in the selected period are counted.");
        t.info("Employees trained = distinct employees marked Present (assessment score 7/10 or above). Training hours: 1 day = 8 hours.");

        int sl = 1;
        int totalSessions = 0;
        int totalHours = 0;
        java.util.Set<String> distinctTrained = new java.util.HashSet<>();
        for (Map.Entry<String, List<TrainingSession>> entry : grouped.entrySet()) {
            int sessionCount = entry.getValue().size();
            int hours = 0;
            java.util.Set<String> trained = new java.util.HashSet<>();
            for (TrainingSession s : entry.getValue()) {
                hours += s.getTrainingHours();
                for (Attendance a : attendanceBySession.getOrDefault(s.getId(), List.of())) {
                    if (a.getStatus() == AttendanceStatus.PRESENT) {
                        trained.add(a.getEmployee().getId());
                    }
                }
            }
            totalSessions += sessionCount;
            totalHours += hours;
            distinctTrained.addAll(trained);
            t.row(String.valueOf(sl++), entry.getKey(), String.valueOf(sessionCount), String.valueOf(trained.size()), String.valueOf(hours));
        }
        t.footer("Total: Sessions " + totalSessions + "     Employees Trained (distinct) " + distinctTrained.size()
                + "     Training Hours " + totalHours);
        return t;
    }

    // ------------------------------------------------------------------
    // 5. Training Feedback Summary - Overall Trainings
    // ------------------------------------------------------------------
    @Transactional(readOnly = true)
    public ReportTable feedbackSummary(LocalDate from, LocalDate to) {
        if (from != null && to != null && to.isBefore(from)) {
            throw ApiException.badRequest("'To Date' cannot be earlier than 'From Date'.");
        }
        List<Feedback> feedbacks = feedbackRepository.findAllDetailed().stream()
                .filter(f -> inRange(f.getAttendance().getSession().getDateFrom(), from, to))
                .toList();

        Map<String, List<Feedback>> grouped = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Feedback f : feedbacks) {
            TrainingSession s = f.getAttendance().getSession();
            grouped.computeIfAbsent(TrainingCatalog.displayName(s.getTrainingType(), s.getCustomTrainingName()), k -> new ArrayList<>()).add(f);
        }

        ReportTable t = new ReportTable()
                .title("TRAINING FEEDBACK SUMMARY")
                .subtitle(from == null && to == null ? "Overall - all trainings conducted so far"
                        : "Period: " + (from == null ? "beginning" : Formats.date(from)) + " to " + (to == null ? Formats.date(LocalDate.now()) : Formats.date(to)))
                .file("Feedback_Summary_" + Formats.fileDate(to == null ? LocalDate.now() : to), "Feedback Summary")
                .columns("Sl. No.", "Name of the Training", "Responses", "Trainer - Average Star Rating",
                        "Training Content - Average Star Rating", "Training Duration - Average Star Rating",
                        "Training Facility - Average Star Rating", "Overall Average");
        t.info("Ratings are on a 5-point scale: 1 = Poor, 2 = Fair, 3 = Good, 4 = Very Good, 5 = Excellent.");

        int sl = 1;
        for (Map.Entry<String, List<Feedback>> entry : grouped.entrySet()) {
            List<Feedback> list = entry.getValue();
            double[] avg = averages(list);
            t.row(String.valueOf(sl++), entry.getKey(), String.valueOf(list.size()),
                    Formats.fixed(avg[0]), Formats.fixed(avg[1]), Formats.fixed(avg[2]), Formats.fixed(avg[3]), Formats.fixed(avg[4]));
        }
        if (!feedbacks.isEmpty()) {
            double[] overall = averages(feedbacks);
            t.footer("Overall: Responses " + feedbacks.size() + "     Trainer " + Formats.fixed(overall[0])
                    + "     Content " + Formats.fixed(overall[1]) + "     Duration " + Formats.fixed(overall[2])
                    + "     Facility " + Formats.fixed(overall[3]) + "     Overall " + Formats.fixed(overall[4]));
        } else {
            t.footer("No feedback has been submitted for the selected period.");
        }
        return t;
    }

    // ------------------------------------------------------------------
    // 6. Training Feedback Remarks - Training Name wise (selected duration)
    // ------------------------------------------------------------------
    @Transactional(readOnly = true)
    public ReportTable feedbackRemarks(String trainingTypeId, LocalDate from, LocalDate to) {
        validateRange(from, to);
        TrainingType selectedType = null;
        if (trainingTypeId != null && !trainingTypeId.isBlank()) {
            selectedType = requireType(trainingTypeId.trim());
        }
        TrainingType typeFilter = selectedType;
        List<Feedback> feedbacks = feedbackRepository.findAllDetailed().stream()
                .filter(f -> f.getRemarks() != null && !f.getRemarks().isBlank())
                .filter(f -> inRange(f.getAttendance().getSession().getDateFrom(), from, to))
                .filter(f -> typeFilter == null || typeFilter.getId().equals(f.getAttendance().getSession().getTrainingType().getId()))
                .sorted(Comparator
                        .comparing((Feedback f) -> TrainingCatalog.displayName(f.getAttendance().getSession().getTrainingType(),
                                f.getAttendance().getSession().getCustomTrainingName()), String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(f -> f.getAttendance().getSession().getDateFrom(), Comparator.reverseOrder())
                        .thenComparing(f -> f.getAttendance().getEmployee().getEmpNo()))
                .toList();

        ReportTable t = new ReportTable()
                .title("TRAINING FEEDBACK REMARKS")
                .subtitle("Period: " + Formats.date(from) + " to " + Formats.date(to))
                .file("Feedback_Remarks_" + Formats.fileDate(from) + "_" + Formats.fileDate(to), "Feedback Remarks")
                .wideText(true)
                .columns("Sl. No.", "Training Name", "Training Date", "Employee Number", "Employee Name",
                        "Department", "Designation", "Remarks");
        t.info("Training Name: " + (selectedType == null ? "All trainings" : selectedType.getName()));

        int sl = 1;
        for (Feedback f : feedbacks) {
            Attendance a = f.getAttendance();
            TrainingSession s = a.getSession();
            Employee e = a.getEmployee();
            t.row(String.valueOf(sl++),
                    TrainingCatalog.displayName(s.getTrainingType(), s.getCustomTrainingName()),
                    Formats.date(s.getDateFrom()), e.getEmpNo(), e.getName(), e.getDepartment(), e.getDesignation(),
                    f.getRemarks().trim());
        }
        t.footer("Total Remarks: " + feedbacks.size());
        return t;
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private static boolean inRange(LocalDate date, LocalDate from, LocalDate to) {
        if (from != null && date.isBefore(from)) {
            return false;
        }
        return to == null || !date.isAfter(to);
    }

    /** Returns [trainer, content, duration, facility, overall] rounded to 2 decimals. */
    private static double[] averages(List<Feedback> list) {
        int n = list.size();
        if (n == 0) {
            return new double[]{0, 0, 0, 0, 0};
        }
        double trainer = 0, content = 0, duration = 0, facility = 0;
        for (Feedback f : list) {
            trainer += f.getTrainerRating();
            content += f.getContentRating();
            duration += f.getDurationRating();
            facility += f.getFacilityRating();
        }
        trainer /= n;
        content /= n;
        duration /= n;
        facility /= n;
        double overall = (trainer + content + duration + facility) / 4.0;
        return new double[]{round2(trainer), round2(content), round2(duration), round2(facility), round2(overall)};
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static void validateRange(LocalDate from, LocalDate to) {
        if (from == null || to == null) {
            throw ApiException.badRequest("Select both the From Date and To Date for the report.");
        }
        if (to.isBefore(from)) {
            throw ApiException.badRequest("'To Date' cannot be earlier than 'From Date'.");
        }
    }

    private TrainingType requireType(String id) {
        if (id == null || id.isBlank()) {
            throw ApiException.badRequest("Select a training name.");
        }
        return trainingTypeRepository.findById(id.trim())
                .orElseThrow(() -> ApiException.notFound("Training type not found."));
    }

    private static String trainerNames(TrainingSession s) {
        return s.getTrainers().stream().map(SessionTrainer::getTrainerName).collect(Collectors.joining(", "));
    }

    private static String nullToEmpty(String v) {
        return v == null ? "" : v;
    }

    private static String filePart(String name) {
        String cleaned = name.replaceAll("[^A-Za-z0-9]+", "_").replaceAll("^_+|_+$", "");
        if (cleaned.length() > 60) {
            cleaned = cleaned.substring(0, 60);
        }
        return cleaned.isEmpty() ? "Training" : cleaned;
    }
}
