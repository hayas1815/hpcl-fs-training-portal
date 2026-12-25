package com.hpcl.fs.training.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Training type (programme master) payloads. */
public final class TrainingTypeDtos {
    private TrainingTypeDtos() {
    }

    public record TrainingTypeDto(
            String id,
            String name,
            Integer frequencyMonths,
            boolean recurringReport,
            List<String> applicableDepartments,
            boolean custom,
            boolean active,
            boolean other,
            long questionCount) {
    }

    public record TrainingTypeRequest(
            @NotBlank(message = "Training name is required")
            @Size(max = 200, message = "Training name can be at most 200 characters") String name,
            @Min(value = 1, message = "Frequency must be at least 1 month")
            @Max(value = 120, message = "Frequency cannot exceed 120 months") Integer frequencyMonths,
            boolean recurringReport,
            List<String> applicableDepartments,
            Boolean active) {
    }
}
