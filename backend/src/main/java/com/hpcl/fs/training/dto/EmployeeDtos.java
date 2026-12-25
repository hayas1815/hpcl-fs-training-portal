package com.hpcl.fs.training.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Employee master payloads. */
public final class EmployeeDtos {
    private EmployeeDtos() {
    }

    public record EmployeeDto(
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
            boolean active) {
    }

    public record EmployeeRequest(
            @NotBlank(message = "Employee number is required")
            @Pattern(regexp = "\\d{8}", message = "Employee number must be exactly 8 digits") String empNo,
            @NotBlank(message = "Employee name is required")
            @Size(max = 120, message = "Employee name can be at most 120 characters") String name,
            @NotBlank(message = "Grade is required") @Size(max = 10, message = "Grade can be at most 10 characters") String grade,
            @NotBlank(message = "Designation is required") @Size(max = 120, message = "Designation can be at most 120 characters") String designation,
            @NotBlank(message = "Department is required") @Size(max = 100, message = "Department can be at most 100 characters") String department,
            @NotBlank(message = "Section is required") @Size(max = 100, message = "Section can be at most 100 characters") String section,
            @NotBlank(message = "Gender is required") @Pattern(regexp = "(?i)Male|Female|Other", message = "Gender must be Male, Female or Other") String gender,
            @NotBlank(message = "Email is required") @Email(message = "Email is not valid") @Size(max = 120, message = "Email can be at most 120 characters") String email,
            @Size(max = 120, message = "RO name can be at most 120 characters") String roName,
            @Email(message = "RO email is not valid") @Size(max = 120, message = "RO email can be at most 120 characters") String roEmail) {
    }

    public record EmployeePageDto(
            List<EmployeeDto> content,
            long totalElements,
            int page,
            int size,
            int totalPages) {
    }

    public record ImportResult(int imported, int updated, int skipped, List<String> errors) {
        public static ImportResult empty() {
            return new ImportResult(0, 0, 0, List.of());
        }
    }
}
