package com.hpcl.fs.training.service;

import com.hpcl.fs.training.domain.Attendance;
import com.hpcl.fs.training.domain.AttendanceStatus;
import com.hpcl.fs.training.domain.Employee;
import com.hpcl.fs.training.domain.Feedback;
import com.hpcl.fs.training.domain.TrainingSession;
import com.hpcl.fs.training.domain.TrainingType;
import com.hpcl.fs.training.dto.DashboardDtos;
import com.hpcl.fs.training.dto.SessionDtos;
import com.hpcl.fs.training.repository.AttendanceRepository;
import com.hpcl.fs.training.repository.EmployeeRepository;
import com.hpcl.fs.training.repository.FeedbackRepository;
import com.hpcl.fs.training.repository.TrainingSessionRepository;
import com.hpcl.fs.training.repository.TrainingTypeRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Aggregates the numbers shown on the officer dashboard. */
@Service
public class DashboardService {

    private final EmployeeRepository employeeRepository;
    private final TrainingSessionRepository sessionRepository;
    private final AttendanceRepository attendanceRepository;
    private final FeedbackRepository feedbackRepository;
    private final TrainingTypeRepository trainingTypeRepository;
    private final SessionService sessionService;
    private final ComplianceService complianceService;

    public DashboardService(EmployeeRepository employeeRepository,
                            TrainingSessionRepository sessionRepository,
                            AttendanceRepository attendanceRepository,
                            FeedbackRepository feedbackRepository,
                            TrainingTypeRepository trainingTypeRepository,
                            SessionService sessionService,
                            ComplianceService complianceService) {
        this.employeeRepository = employeeRepository;
        this.sessionRepository = sessionRepository;
        this.attendanceRepository = attendanceRepository;
        this.feedbackRepository = feedbackRepository;
        this.trainingTypeRepository = trainingTypeRepository;
        this.sessionService = sessionService;
        this.complianceService = complianceService;
    }

    @Transactional(readOnly = true)
    public DashboardDtos.DashboardDto load() {
        LocalDate today = LocalDate.now();
        List<Employee> activeEmployees = employeeRepository.findByActiveTrueOrderByDepartmentAscEmpNoAsc();
        List<TrainingSession> sessions = sessionRepository.findAllByOrderByDateFromDescCreatedAtDesc();
        List<Attendance> allAttendance = attendanceRepository.findAll();
        List<Feedback> allFeedback = feedbackRepository.findAll();

        long present = allAttendance.stream().filter(a -> a.getStatus() == AttendanceStatus.PRESENT).count();
        long awaiting = allAttendance.stream().filter(a -> a.getStatus() == AttendanceStatus.AWAITING_ASSESSMENT).count();
        long absent = allAttendance.stream().filter(a -> a.getStatus() == AttendanceStatus.ABSENT).count();
        // Assessment pass rate only considers attendance that came through an online assessment
        // (legacy records marked Present manually have no totalQuestions and are excluded).
        long assessedPresent = allAttendance.stream()
                .filter(a -> a.getStatus() == AttendanceStatus.PRESENT && a.getTotalQuestions() != null).count();
        long attempted = assessedPresent + absent;
        double passRate = attempted == 0 ? 0 : round1(assessedPresent * 100.0 / attempted);

        double ratingSum = 0;
        for (Feedback f : allFeedback) {
            ratingSum += f.getTrainerRating() + f.getContentRating() + f.getDurationRating() + f.getFacilityRating();
        }
        double feedbackAverage = allFeedback.isEmpty() ? 0 : round2(ratingSum / (allFeedback.size() * 4.0));

        int year = today.getYear();
        int sessionsThisYear = (int) sessions.stream().filter(s -> s.getDateFrom().getYear() == year).count();

        // Pending compliance for the recurring programmes (frequency based).
        List<TrainingType> recurring = trainingTypeRepository.findByRecurringReportTrueAndActiveTrueOrderBySortOrderAsc();
        List<DashboardDtos.PendingProgrammeDto> pendingProgrammes = new ArrayList<>();
        long pendingTotal = 0;
        for (TrainingType type : recurring) {
            List<String> applicable = TrainingTypeService.splitDepartments(type.getApplicableDepartments());
            List<Employee> target = activeEmployees.stream()
                    .filter(e -> applicable.isEmpty() || applicable.stream().anyMatch(d -> d.equalsIgnoreCase(e.getDepartment())))
                    .toList();
            Map<String, LocalDate> lastDates = complianceService.lastTrainingDates(type.getId(), today);
            long pending = target.stream()
                    .filter(e -> ComplianceService.isPending(lastDates.get(e.getId()), type.getFrequencyMonths(), today))
                    .count();
            long compliant = target.size() - pending;
            pendingTotal += pending;
            double pendingPercent = target.isEmpty() ? 0 : round1(pending * 100.0 / target.size());
            pendingProgrammes.add(new DashboardDtos.PendingProgrammeDto(type.getId(), type.getName(),
                    type.getFrequencyMonths(), pending, compliant, target.size(), pendingPercent));
        }

        // Attendance grouped by session for the monthly trend.
        Map<String, List<Attendance>> attendanceBySession = new HashMap<>();
        for (Attendance a : allAttendance) {
            attendanceBySession.computeIfAbsent(a.getSession().getId(), k -> new ArrayList<>()).add(a);
        }
        Map<YearMonth, List<TrainingSession>> sessionsByMonth = new HashMap<>();
        for (TrainingSession s : sessions) {
            sessionsByMonth.computeIfAbsent(YearMonth.from(s.getDateFrom()), k -> new ArrayList<>()).add(s);
        }
        List<DashboardDtos.MonthlyPoint> trend = new ArrayList<>();
        YearMonth currentMonth = YearMonth.from(today);
        for (int i = 7; i >= 0; i--) {
            YearMonth ym = currentMonth.minusMonths(i);
            List<TrainingSession> monthSessions = sessionsByMonth.getOrDefault(ym, List.of());
            int trained = 0;
            for (TrainingSession s : monthSessions) {
                for (Attendance a : attendanceBySession.getOrDefault(s.getId(), List.of())) {
                    if (a.getStatus() == AttendanceStatus.PRESENT) {
                        trained++;
                    }
                }
            }
            String label = ym.getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH) + " " + ym.getYear();
            trend.add(new DashboardDtos.MonthlyPoint(label, ym.toString(), monthSessions.size(), trained));
        }

        List<SessionDtos.SessionSummaryDto> summaries = sessionService.list();
        List<SessionDtos.SessionSummaryDto> recent = summaries.stream().limit(5).toList();
        List<SessionDtos.SessionSummaryDto> upcoming = summaries.stream()
                .filter(s -> s.dateFrom().isAfter(today))
                .sorted(Comparator.comparing(SessionDtos.SessionSummaryDto::dateFrom))
                .limit(5)
                .toList();

        return new DashboardDtos.DashboardDto(
                activeEmployees.size(), sessions.size(), sessionsThisYear,
                present, awaiting, absent, passRate, feedbackAverage, allFeedback.size(),
                pendingTotal, recurring.size(), pendingProgrammes, trend, recent, upcoming);
    }

    private static double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
