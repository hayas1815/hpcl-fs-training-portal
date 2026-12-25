package com.hpcl.fs.training.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Question bank payloads. */
public final class QuestionDtos {
    private QuestionDtos() {
    }

    public record QuestionDto(
            String id,
            String trainingTypeId,
            String trainingTypeName,
            String questionText,
            String optionA,
            String optionB,
            String optionC,
            String optionD,
            String correctOption,
            boolean active) {
    }

    public record QuestionRequest(
            @NotBlank(message = "Training name is required") String trainingTypeId,
            @NotBlank(message = "Question text is required")
            @Size(max = 1000, message = "Question text can be at most 1000 characters") String questionText,
            @NotBlank(message = "Option A is required") @Size(max = 500) String optionA,
            @NotBlank(message = "Option B is required") @Size(max = 500) String optionB,
            @NotBlank(message = "Option C is required") @Size(max = 500) String optionC,
            @NotBlank(message = "Option D is required") @Size(max = 500) String optionD,
            @NotBlank(message = "Correct option is required")
            @Pattern(regexp = "(?i)[ABCD]", message = "Correct option must be A, B, C or D") String correctOption) {
    }

    public record QuestionImportResult(int imported, List<String> errors) {
    }
}
