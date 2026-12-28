package com.hpcl.fs.training.service;

import com.hpcl.fs.training.domain.AppUser;
import com.hpcl.fs.training.domain.PasswordResetToken;
import com.hpcl.fs.training.dto.AuthDtos;
import com.hpcl.fs.training.repository.AppUserRepository;
import com.hpcl.fs.training.repository.PasswordResetTokenRepository;
import com.hpcl.fs.training.security.JwtService;
import com.hpcl.fs.training.web.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** Login, password management and password recovery for the designated F&S Officer account. */
@Service
public class AuthService {

    private final AppUserRepository userRepository;
    private final PasswordResetTokenRepository resetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final SecureRandom secureRandom = new SecureRandom();

    @Value("${app.password-reset.expiry-minutes:30}")
    private long resetExpiryMinutes;

    @Value("${app.ui-base-url:http://localhost:8080}")
    private String uiBaseUrl;

    public AuthService(AppUserRepository userRepository,
                       PasswordResetTokenRepository resetTokenRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       NotificationService notificationService,
                       AuditService auditService) {
        this.userRepository = userRepository;
        this.resetTokenRepository = resetTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.notificationService = notificationService;
        this.auditService = auditService;
    }

    @Transactional
    public AuthDtos.LoginResponse login(AuthDtos.LoginRequest request) {
        String username = request.username() == null ? "" : request.username().trim();
        AppUser user = userRepository.findByUsernameIgnoreCase(username)
                .filter(AppUser::isActive)
                .orElseThrow(() -> ApiException.unauthorized("Invalid username or password."));
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw ApiException.unauthorized("Invalid username or password.");
        }
        String token = jwtService.generateToken(user.getUsername(), user.getRole());
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("username", user.getUsername());
        details.put("role", user.getRole());
        auditService.recordAs(user.getUsername(), "LOGIN", AuditService.CATEGORY_AUTH, "AppUser", user.getId(),
                user.getUsername(), "Signed in as " + user.getUsername(), details, null, null);
        return new AuthDtos.LoginResponse(token, toDto(user));
    }

    @Transactional(readOnly = true)
    public AuthDtos.UserDto me(String username) {
        AppUser user = userRepository.findByUsernameIgnoreCase(username)
                .orElseThrow(() -> ApiException.unauthorized("Account not found."));
        return toDto(user);
    }

    @Transactional
    public void changePassword(String username, AuthDtos.ChangePasswordRequest request) {
        AppUser user = userRepository.findByUsernameIgnoreCase(username)
                .orElseThrow(() -> ApiException.unauthorized("Account not found."));
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw ApiException.badRequest("The current password is incorrect.");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        auditService.recordAs(user.getUsername(), "PASSWORD_CHANGED", AuditService.CATEGORY_AUTH, "AppUser",
                user.getId(), user.getUsername(), "Changed the password for " + user.getUsername(),
                Map.of("username", user.getUsername()), null, null);
    }

    /**
     * Prepares a single-use password reset token. When SMTP mail is enabled and succeeds the link is
     * emailed only; until mail setup is finalized (demo mode) the link is returned so the officer can
     * still reset the password.
     */
    @Transactional
    public AuthDtos.ForgotPasswordResponse forgotPassword(AuthDtos.ForgotPasswordRequest request) {
        String identifier = request.identifier() == null ? "" : request.identifier().trim();
        Optional<AppUser> found = userRepository.findByUsernameIgnoreCase(identifier)
                .or(() -> userRepository.findByEmailIgnoreCase(identifier))
                .filter(AppUser::isActive);
        if (found.isEmpty()) {
            auditService.recordAs(identifier.isBlank() ? "anonymous" : identifier, "PASSWORD_RESET_REQUESTED",
                    AuditService.CATEGORY_AUTH, "AppUser", identifier, identifier,
                    "Password reset requested for unrecognised account '" + identifier + "'",
                    Map.of("identifier", identifier, "accountFound", false), null, null);
            return new AuthDtos.ForgotPasswordResponse(
                    "If the account exists, password reset instructions have been prepared.", false, false, null, null);
        }

        AppUser user = found.get();
        LocalDateTime now = LocalDateTime.now();
        for (PasswordResetToken previous : resetTokenRepository.findByUserIdAndUsedAtIsNull(user.getId())) {
            previous.setUsedAt(now);
            resetTokenRepository.save(previous);
        }

        String rawToken = generateToken();
        PasswordResetToken token = new PasswordResetToken();
        token.setUserId(user.getId());
        token.setTokenHash(hashToken(rawToken));
        token.setExpiresAt(now.plusMinutes(Math.max(resetExpiryMinutes, 1)));
        token.setCreatedAt(now);
        resetTokenRepository.save(token);

        String base = uiBaseUrl == null ? "" : uiBaseUrl.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        String resetLink = base + "/reset-password?token=" + rawToken;

        boolean mailSent = false;
        if (user.getEmail() != null && !user.getEmail().isBlank()) {
            mailSent = notificationService.sendPasswordReset(user.getEmail(), user.getFullName(), user.getUsername(), resetLink);
        }

        Map<String, Object> details = new LinkedHashMap<>();
        details.put("username", user.getUsername());
        details.put("accountFound", true);
        details.put("mailSent", mailSent);
        details.put("emailConfigured", user.getEmail() != null && !user.getEmail().isBlank());
        details.put("demoLinkReturned", !mailSent);
        auditService.recordAs(user.getUsername(), "PASSWORD_RESET_REQUESTED", AuditService.CATEGORY_AUTH,
                "AppUser", user.getId(), user.getUsername(),
                "Password reset requested for " + user.getUsername()
                        + (mailSent ? " (reset link emailed)" : " (demo reset link generated)"),
                details, null, null);

        if (mailSent) {
            return new AuthDtos.ForgotPasswordResponse(
                    "A password reset link has been sent to the registered email address.", true, false, null, null);
        }
        return new AuthDtos.ForgotPasswordResponse(
                "Email delivery is not configured yet, so a demo reset link has been generated below. "
                        + "Use it to set a new password now. Once email/SMTP setup is finalized, the same link will be sent by email.",
                false, true, rawToken, resetLink);
    }

    @Transactional(readOnly = true)
    public AuthDtos.ResetTokenValidation validateResetToken(String rawToken) {
        PasswordResetToken token = rawToken == null || rawToken.isBlank()
                ? null : resetTokenRepository.findByTokenHash(hashToken(rawToken.trim())).orElse(null);
        if (token == null) {
            return new AuthDtos.ResetTokenValidation(false, null, "This password reset link is invalid.");
        }
        if (token.getUsedAt() != null) {
            return new AuthDtos.ResetTokenValidation(false, null, "This password reset link has already been used. Please request a new one.");
        }
        if (!token.getExpiresAt().isAfter(LocalDateTime.now())) {
            return new AuthDtos.ResetTokenValidation(false, null, "This password reset link has expired. Please request a new one.");
        }
        Optional<AppUser> user = userRepository.findById(token.getUserId()).filter(AppUser::isActive);
        if (user.isEmpty()) {
            return new AuthDtos.ResetTokenValidation(false, null, "The account for this reset link is no longer active.");
        }
        return new AuthDtos.ResetTokenValidation(true, user.get().getUsername(), "Reset link is valid.");
    }

    @Transactional
    public void resetPassword(AuthDtos.ResetPasswordRequest request) {
        String rawToken = request.token() == null ? "" : request.token().trim();
        PasswordResetToken token = resetTokenRepository.findByTokenHash(hashToken(rawToken))
                .orElseThrow(() -> ApiException.badRequest("This password reset link is invalid. Please request a new one."));
        if (token.getUsedAt() != null) {
            throw ApiException.badRequest("This password reset link has already been used. Please request a new one.");
        }
        if (!token.getExpiresAt().isAfter(LocalDateTime.now())) {
            throw ApiException.badRequest("This password reset link has expired. Please request a new one.");
        }
        AppUser user = userRepository.findById(token.getUserId())
                .filter(AppUser::isActive)
                .orElseThrow(() -> ApiException.badRequest("The account for this reset link is no longer active."));
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        LocalDateTime now = LocalDateTime.now();
        token.setUsedAt(now);
        resetTokenRepository.save(token);
        // Any other outstanding links for the same account are invalidated too.
        for (PasswordResetToken other : resetTokenRepository.findByUserIdAndUsedAtIsNull(user.getId())) {
            other.setUsedAt(now);
            resetTokenRepository.save(other);
        }
        auditService.recordAs(user.getUsername(), "PASSWORD_RESET_COMPLETED", AuditService.CATEGORY_AUTH,
                "AppUser", user.getId(), user.getUsername(),
                "Password was reset using a recovery link for " + user.getUsername(),
                Map.of("username", user.getUsername()), null, null);
    }

    private String generateToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String hashToken(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("Could not hash reset token.", ex);
        }
    }

    private AuthDtos.UserDto toDto(AppUser user) {
        return new AuthDtos.UserDto(user.getUsername(), user.getFullName(), user.getRole());
    }
}
