package com.hpcl.fs.training.service;

import com.hpcl.fs.training.domain.Attendance;
import com.hpcl.fs.training.domain.AttendanceStatus;
import com.hpcl.fs.training.repository.AttendanceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Frequency / pending compliance rules.
 *
 * Rule: a training with frequency F months (for example Work Permit Refresher = 24 months)
 * stays valid until lastTrainingDate + F months. An employee is PENDING as on a date when
 * the employee has never been marked PRESENT for that training, or when the due date is on
 * or before the selected date. Only attendance with status PRESENT counts (i.e. the
 * participant has scored at least 7/10).
 */
@Service
public class ComplianceService {

    private final AttendanceRepository attendanceRepository;

    public ComplianceService(AttendanceRepository attendanceRepository) {
        this.attendanceRepository = attendanceRepository;
    }

    /** Employee id -> most recent PRESENT training date for the programme, on or before asOn. */
    @Transactional(readOnly = true)
    public Map<String, LocalDate> lastTrainingDates(String trainingTypeId, LocalDate asOn) {
        return attendanceRepository.findForPending(trainingTypeId, AttendanceStatus.PRESENT, asOn).stream()
                .collect(Collectors.toMap(
                        a -> a.getEmployee().getId(),
                        a -> a.getSession().getDateFrom(),
                        (d1, d2) -> d1.isAfter(d2) ? d1 : d2));
    }

    public static LocalDate dueDate(LocalDate lastTrainingDate, Integer frequencyMonths) {
        if (lastTrainingDate == null || frequencyMonths == null) {
            return null;
        }
        return lastTrainingDate.plusMonths(frequencyMonths);
    }

    public static boolean isPending(LocalDate lastTrainingDate, Integer frequencyMonths, LocalDate asOn) {
        if (lastTrainingDate == null) {
            return true;
        }
        if (frequencyMonths == null) {
            return false;
        }
        LocalDate due = lastTrainingDate.plusMonths(frequencyMonths);
        return !due.isAfter(asOn);
    }
}
