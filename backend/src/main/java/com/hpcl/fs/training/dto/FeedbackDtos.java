package com.hpcl.fs.training.dto;

/** Training feedback payloads. */
public final class FeedbackDtos {
    private FeedbackDtos() {
    }

    public record FeedbackDto(
            String id,
            String empNo,
            String employeeName,
            String designation,
            String department,
            int trainerRating,
            int contentRating,
            int durationRating,
            int facilityRating,
            String remarks,
            java.time.LocalDateTime submittedAt) {
    }
}
