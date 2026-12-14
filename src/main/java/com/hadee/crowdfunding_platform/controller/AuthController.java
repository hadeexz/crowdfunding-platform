package com.hadee.crowdfunding_platform.controller;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.hadee.crowdfunding_platform.dto.LoginRequest;
import com.hadee.crowdfunding_platform.dto.LoginResponse;
import com.hadee.crowdfunding_platform.dto.RegisterRequest;
import com.hadee.crowdfunding_platform.dto.ResendCodeRequest;
import com.hadee.crowdfunding_platform.dto.ResetPasswordRequest;
import com.hadee.crowdfunding_platform.dto.VerifyEmailRequest;
import com.hadee.crowdfunding_platform.service.EmailVerificationService;
import com.hadee.crowdfunding_platform.dto.UserResponse;
import com.hadee.crowdfunding_platform.security.UserPrincipal;
import com.hadee.crowdfunding_platform.service.AuthService;

import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication", description = "Register, log in, current user")
public class AuthController {

    private final AuthService authService;

    private final EmailVerificationService emailVerificationService;

    public AuthController(AuthService authService,
                          EmailVerificationService emailVerificationService) {
        this.authService = authService;
        this.emailVerificationService = emailVerificationService;
    }

    @Operation(summary = "Confirm your email with the 6-digit code")
    @PostMapping("/verify-email")
    public ResponseEntity<Map<String, String>> verifyEmail(
            @Valid @RequestBody VerifyEmailRequest request) {
        emailVerificationService.verify(request.email(), request.password(), request.code());
        return ResponseEntity.ok(Map.of("message", "Email verified. You can log in now."));
    }

    @Operation(summary = "Forgot password: email a code")
    @PostMapping("/forgot-password")
    public ResponseEntity<Map<String, String>> forgotPassword(
            @Valid @RequestBody ResendCodeRequest request) {
        emailVerificationService.sendResetCode(request.email());
        return ResponseEntity.ok(Map.of("message",
                "If an account exists for this email, a code has been sent."));
    }

    @Operation(summary = "Set a new password with the emailed code")
    @PostMapping("/reset-password")
    public ResponseEntity<Map<String, String>> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request) {
        emailVerificationService.resetPassword(
                request.email(), request.code(), request.newPassword());
        return ResponseEntity.ok(Map.of("message", "Password changed. You can log in now."));
    }

    @Operation(summary = "Send a new code")
    @PostMapping("/resend-code")
    public ResponseEntity<Map<String, String>> resendCode(
            @Valid @RequestBody ResendCodeRequest request) {
        emailVerificationService.resend(request.email());
        return ResponseEntity.ok(Map.of("message",
                "If this account needs verification, a code has been sent."));
    }

    @PostMapping("/register")
    public ResponseEntity<UserResponse> register(@Valid @RequestBody RegisterRequest request) {
        UserResponse response = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Operation(summary = "Log in and get a token")
    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @GetMapping("/me")
    public ResponseEntity<UserResponse> me(@AuthenticationPrincipal UserPrincipal principal) {
        UserResponse response = new UserResponse(
                principal.id(),
                principal.fullName(),
                principal.email(),
                principal.accountType(),
                principal.role(),
                principal.verificationStatus());
        return ResponseEntity.ok(response);
    }
}