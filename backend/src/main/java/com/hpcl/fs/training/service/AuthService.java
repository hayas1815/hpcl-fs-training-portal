package com.hpcl.fs.training.service;

import com.hpcl.fs.training.domain.AppUser;
import com.hpcl.fs.training.dto.AuthDtos;
import com.hpcl.fs.training.repository.AppUserRepository;
import com.hpcl.fs.training.security.JwtService;
import com.hpcl.fs.training.web.ApiException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Login and password management for the designated F&S Officer account. */
@Service
public class AuthService {

    private final AppUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(AppUserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional(readOnly = true)
    public AuthDtos.LoginResponse login(AuthDtos.LoginRequest request) {
        String username = request.username() == null ? "" : request.username().trim();
        AppUser user = userRepository.findByUsernameIgnoreCase(username)
                .filter(AppUser::isActive)
                .orElseThrow(() -> ApiException.unauthorized("Invalid username or password."));
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw ApiException.unauthorized("Invalid username or password.");
        }
        String token = jwtService.generateToken(user.getUsername(), user.getRole());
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
    }

    private AuthDtos.UserDto toDto(AppUser user) {
        return new AuthDtos.UserDto(user.getUsername(), user.getFullName(), user.getRole());
    }
}
