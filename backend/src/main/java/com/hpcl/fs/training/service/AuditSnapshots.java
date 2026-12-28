package com.hpcl.fs.training.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Typed JSON payloads stored on audit entries so recorded actions can be undone or recovered. */
public final class AuditSnapshots {
    private AuditSnapshots() {
    }

    public record IdRef(String id) {
    }

    public record Trainer(String trainerName, String employeeNo, int sortOrder) {
    }

    public record SessionCore(
            String id,
            String sessionCode,
            String accessToken,
            String trainingTypeId,
            String customTrainingName,
            LocalDate dateFrom,
            LocalDate dateTo,
            String duration,
            int trainingHours,
            String venue,
            boolean assessmentOpen,
            String createdBy,
            LocalDateTime createdAt,
            List<Trainer> trainers) {
    }

    public record AttendanceState(
            String id,
            String sessionId,
            String employeeId,
            String empNo,
            String employeeName,
            String status,
            Integer score,
            Integer totalQuestions,
            LocalDateTime attemptedAt,
            LocalDateTime addedAt) {
    }

    public record Attempt(
            String id,
            String attendanceId,
            int attemptNumber,
            String questionIds,
            String selectedAnswers,
            Integer score,
            Boolean passed,
            LocalDateTime startedAt,
            LocalDateTime submittedAt) {
    }

    public record Feedback(
            String id,
            String attendanceId,
            int trainerRating,
            int contentRating,
            int durationRating,
            int facilityRating,
            String remarks,
            LocalDateTime submittedAt) {
    }

    public record SessionFull(SessionCore session, List<AttendanceState> attendance, List<Attempt> attempts, List<Feedback> feedback) {
    }

    public record AttendanceFull(AttendanceState attendance, List<Attempt> attempts, List<Feedback> feedback) {
    }

    public record AttendanceAddUndo(List<String> attendanceIds) {
    }

    public record AssessmentSubmitUndo(
            String attemptId,
            String attendanceId,
            String previousStatus,
            Integer previousScore,
            Integer previousTotalQuestions,
            LocalDateTime previousAttemptedAt) {
    }

    public record FeedbackDeleteUndo(String feedbackId, String attendanceId) {
    }

    public record EmployeeSnapshot(
            String id,
            String empNo,
            String name,
            String grade,
            String designation,
            String department,
            String section,
            String gender,
            String email,
            String roName,
            String roEmail,
            boolean active,
            LocalDateTime createdAt) {
    }

    public record EmployeeImportUndo(List<String> createdIds, List<EmployeeSnapshot> updatedBefore) {
    }

    public record QuestionSnapshot(
            String id,
            String trainingTypeId,
            String questionText,
            String optionA,
            String optionB,
            String optionC,
            String optionD,
            String correctOption,
            boolean active,
            LocalDateTime createdAt) {
    }

    public record QuestionImportUndo(List<String> createdIds) {
    }

    public record TrainingTypeSnapshot(
            String id,
            String name,
            Integer frequencyMonths,
            boolean recurringReport,
            String applicableDepartments,
            boolean custom,
            boolean active,
            int sortOrder,
            LocalDateTime createdAt) {
    }

    public record SessionAssessmentOpenUndo(String sessionId, boolean previousOpen) {
    }

    public record AttendanceResetUndo(AttendanceState previous) {
    }
}
