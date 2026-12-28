package com.hpcl.fs.training.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Authentication payloads. */
public final class AuthDtos {
    private AuthDtos() {
    }

    public record LoginRequest(
            @NotBlank(message = "Username is required") String username,
            @NotBlank(message = "Password is required") String password) {
    }

    public record UserDto(String username, String fullName, String role) {
    }

    public record LoginResponse(String token, UserDto user) {
    }

    public record ChangePasswordRequest(
            @NotBlank(message = "Current password is required") String currentPassword,
            @NotBlank(message = "New password is required")
            @Size(min = 8, max = 72, message = "New password must be at least 8 characters long") String newPassword) {
    }

    public record ForgotPasswordRequest(
            @NotBlank(message = "Enter your username or registered email address.") String identifier) {
    }

    public record ForgotPasswordResponse(
            String message,
            boolean mailSent,
            boolean demoLinkAvailable,
            String resetToken,
            String resetLink) {
    }

    public record ResetPasswordRequest(
            @NotBlank(message = "Reset token is required") String token,
            @NotBlank(message = "New password is required")
            @Size(min = 8, max = 72, message = "New password must be at least 8 characters long") String newPassword) {
    }

    public record ResetTokenValidation(boolean valid, String username, String message) {
    }
}
