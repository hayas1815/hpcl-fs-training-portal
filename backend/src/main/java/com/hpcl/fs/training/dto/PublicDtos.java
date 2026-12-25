package com.hpcl.fs.training.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/** Payloads for the public participant flow (online link shared with attendees). */
public final class PublicDtos {
    private PublicDtos() {
    }

    public record PublicSessionDto(
            String trainingName,
            LocalDate dateFrom,
            LocalDate dateTo,
            String duration,
            int trainingHours,
            String venue,
            List<SessionDtos.TrainerDto> trainers,
            boolean assessmentReady,
            boolean assessmentOpen) {
    }

    public record VerifyRequest(
            @NotBlank(message = "Please enter your 8-digit employee number")
            @Size(max = 8, message = "Employee number must be 8 digits") String empNo) {
    }

    public record PublicQuestionDto(
            String id,
            String questionText,
            String optionA,
            String optionB,
            String optionC,
            String optionD) {
    }

    public record AssessmentStartDto(
            String empNo,
            String participantName,
            String trainingName,
            int totalQuestions,
            int passMark,
            List<PublicQuestionDto> questions) {
    }

    public record AnswerReviewDto(
            String questionId,
            String questionText,
            List<String> options,
            String selectedOption,
            String correctOption,
            boolean correct) {
    }

    public record AssessmentResultDto(
            int score,
            int total,
            boolean passed,
            double percentage,
            String attendanceStatus,
            String message,
            List<AnswerReviewDto> review) {
    }

    public record ParticipantStateDto(
            String empNo,
            String name,
            String designation,
            String grade,
            String department,
            String section,
            String email,
            String attendanceStatus,
            Integer score,
            Integer totalQuestions,
            boolean attemptSubmitted,
            boolean attemptInProgress,
            boolean feedbackSubmitted,
            boolean canStartAssessment,
            boolean bankReady,
            boolean assessmentOpen,
            int questionBankCount,
            int passMark,
            int totalQuestionsInAssessment,
            int attemptCount,
            int retakeLimit,
            boolean retakeAvailable,
            String message,
            AssessmentResultDto result) {
    }

    public record SubmitAssessmentRequest(
            @NotBlank(message = "Employee number is required") String empNo,
            @NotNull(message = "Answers are required")
            @Size(min = 10, max = 10, message = "Exactly 10 answers must be submitted") List<String> answers) {
    }

    public record FeedbackRequest(
            @NotBlank(message = "Employee number is required") String empNo,
            @Min(value = 1, message = "Trainer rating must be between 1 and 5")
            @Max(value = 5, message = "Trainer rating must be between 1 and 5") int trainerRating,
            @Min(value = 1, message = "Content rating must be between 1 and 5")
            @Max(value = 5, message = "Content rating must be between 1 and 5") int contentRating,
            @Min(value = 1, message = "Duration rating must be between 1 and 5")
            @Max(value = 5, message = "Duration rating must be between 1 and 5") int durationRating,
            @Min(value = 1, message = "Facility rating must be between 1 and 5")
            @Max(value = 5, message = "Facility rating must be between 1 and 5") int facilityRating,
            @Size(max = 2000, message = "Remarks can be at most 2000 characters") String remarks) {
    }

    public record FeedbackThanksDto(String message, String attendanceStatus, boolean passed) {
    }
}
