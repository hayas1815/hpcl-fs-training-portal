package com.hpcl.fs.training.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Training session, attendance and feedback payloads used by the officer portal. */
public final class SessionDtos {
    private SessionDtos() {
    }

    public record TrainerDto(String employeeNo, @Size(max = 160, message = "Trainer name can be at most 160 characters") String name) {
    }

    public record SessionRequest(
            @NotBlank(message = "Training name is required") String trainingTypeId,
            @Size(max = 160, message = "Training name can be at most 160 characters") String customTrainingName,
            @NotNull(message = "From date is required") LocalDate dateFrom,
            @NotNull(message = "To date is required") LocalDate dateTo,
            @NotBlank(message = "Duration is required") String duration,
            @NotBlank(message = "Venue is required") String venue,
            @Size(max = 160, message = "Venue can be at most 160 characters") String customVenue,
            @Valid List<TrainerDto> trainers,
            List<String> attendees) {
    }

    public record SessionSummaryDto(
            String id,
            String sessionCode,
            String trainingTypeId,
            String trainingName,
            boolean otherTraining,
            LocalDate dateFrom,
            LocalDate dateTo,
            String duration,
            int trainingHours,
            String venue,
            List<String> trainers,
            int totalAttendees,
            int presentCount,
            int awaitingCount,
            int absentCount,
            boolean assessmentOpen,
            boolean assessmentReady,
            int questionBankCount,
            int feedbackCount) {
    }

    public record AttemptHistoryDto(
            int attemptNumber,
            int score,
            Integer totalQuestions,
            boolean passed,
            LocalDateTime startedAt,
            LocalDateTime submittedAt) {
    }

    public record AttendanceDto(
            String id,
            String empNo,
            String name,
            String designation,
            String grade,
            String department,
            String section,
            String gender,
            String email,
            String status,
            Integer score,
            Integer totalQuestions,
            LocalDateTime attemptedAt,
            boolean attemptSubmitted,
            boolean feedbackSubmitted,
            List<AttemptHistoryDto> attemptHistory) {
    }

    public record FeedbackSummaryDto(
            int responses,
            double trainerAvg,
            double contentAvg,
            double durationAvg,
            double facilityAvg,
            double overallAvg) {
    }

    public record SessionDetailDto(
            String id,
            String sessionCode,
            String accessToken,
            String trainingTypeId,
            String trainingTypeName,
            String customTrainingName,
            String trainingName,
            boolean otherTraining,
            Integer frequencyMonths,
            boolean recurringReport,
            LocalDate dateFrom,
            LocalDate dateTo,
            String duration,
            int trainingHours,
            String venue,
            boolean assessmentOpen,
            boolean assessmentReady,
            int questionBankCount,
            int requiredQuestions,
            List<TrainerDto> trainers,
            List<AttendanceDto> attendees,
            List<FeedbackDtos.FeedbackDto> feedback,
            FeedbackSummaryDto feedbackSummary,
            int totalAttendees,
            int presentCount,
            int awaitingCount,
            int absentCount,
            int feedbackCount,
            String createdBy,
            LocalDateTime createdAt) {
    }

    public record AddAttendanceRequest(
            @NotEmpty(message = "Add at least one employee number") List<String> empNos) {
    }

    public record AddAttendanceResult(int added, int skipped, List<String> skippedDetails, SessionDetailDto session) {
    }

    public record ToggleAssessmentRequest(boolean open) {
    }
}
