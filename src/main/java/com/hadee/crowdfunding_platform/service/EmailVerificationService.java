package com.hadee.crowdfunding_platform.service;

import java.security.SecureRandom;
import java.time.LocalDateTime;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hadee.crowdfunding_platform.entity.User;
import com.hadee.crowdfunding_platform.exception.ConflictException;
import com.hadee.crowdfunding_platform.mail.EmailSender;
import com.hadee.crowdfunding_platform.repository.UserRepository;

@Service
public class EmailVerificationService {

    static final int CODE_MINUTES = 10;
    static final int MAX_ATTEMPTS = 5;
    static final int WAIT_SECONDS = 60;
    private static final String WRONG = "Wrong email, password or code";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailSender emailSender;
    private final SecureRandom random = new SecureRandom();

    public EmailVerificationService(UserRepository userRepository,
                                    PasswordEncoder passwordEncoder,
                                    EmailSender emailSender) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailSender = emailSender;
    }

    // Was a code sent less than a minute ago?
    public boolean sentRecently(User user) {
        return user.getEmailCodeSentAt() != null
                && user.getEmailCodeSentAt().isAfter(LocalDateTime.now().minusSeconds(WAIT_SECONDS));
    }

    // Makes a new code, stores only its hash, and emails the real code
    public void sendCode(User user) {
        String code = String.format("%06d", random.nextInt(1_000_000));
        LocalDateTime now = LocalDateTime.now();

        user.setEmailCodeHash(passwordEncoder.encode(code));
        user.setEmailCodeExpiresAt(now.plusMinutes(CODE_MINUTES));
        user.setEmailCodeSentAt(now);
        user.setEmailCodeAttempts(0);
        userRepository.save(user);

        emailSender.sendCode(user.getEmail(), code);
    }

    // noRollbackFor: a wrong try must stay counted even though we throw an error
    @Transactional(noRollbackFor = { IllegalArgumentException.class, ConflictException.class })
    public void verify(String email, String password, String code) {
        User user = userRepository.findByEmail(email.trim().toLowerCase())
                .orElseThrow(() -> new IllegalArgumentException(WRONG));

        if (user.isEmailVerified() || user.getEmailCodeHash() == null) {
            throw new IllegalArgumentException(WRONG);
        }

        // Count the try in the database first, so parallel guesses cannot skip the limit
        if (userRepository.useOneAttempt(user.getId(), MAX_ATTEMPTS) == 0) {
            throw new ConflictException("Too many wrong tries. Please ask for a new code.");
        }

        if (user.getEmailCodeExpiresAt().isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("This code has expired. Please ask for a new one.");
        }

        if (!passwordEncoder.matches(password, user.getPasswordHash())
                || !passwordEncoder.matches(code, user.getEmailCodeHash())) {
            throw new IllegalArgumentException(WRONG);
        }

        user.setEmailVerified(true);
        user.setEmailCodeHash(null);
        user.setEmailCodeExpiresAt(null);
        user.setEmailCodeAttempts(0);
    }

    // Forgot password: email a code. Says nothing about whether the account exists.
    @Transactional
    public void sendResetCode(String email) {
        userRepository.findByEmail(email.trim().toLowerCase())
                .filter(user -> !user.isBanned() && !sentRecently(user))
                .ifPresent(this::sendCode);
    }

    // The code proves the person owns the email, so they may choose a new password
    @Transactional(noRollbackFor = { IllegalArgumentException.class, ConflictException.class })
    public void resetPassword(String email, String code, String newPassword) {
        String wrong = "Wrong email or code";
        User user = userRepository.findByEmail(email.trim().toLowerCase())
                .filter(found -> !found.isBanned() && found.getEmailCodeHash() != null)
                .orElseThrow(() -> new IllegalArgumentException(wrong));

        if (userRepository.useOneAttempt(user.getId(), MAX_ATTEMPTS) == 0) {
            throw new ConflictException("Too many wrong tries. Please ask for a new code.");
        }
        if (user.getEmailCodeExpiresAt().isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("This code has expired. Please ask for a new one.");
        }
        if (!passwordEncoder.matches(code, user.getEmailCodeHash())) {
            throw new IllegalArgumentException(wrong);
        }

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setEmailVerified(true);
        user.setEmailCodeHash(null);      // a code works only once
        user.setEmailCodeExpiresAt(null);
        user.setEmailCodeAttempts(0);
    }

    // Says nothing about whether the account exists
    @Transactional
    public void resend(String email) {
        userRepository.findByEmail(email.trim().toLowerCase())
                .filter(user -> !user.isEmailVerified() && !sentRecently(user))
                .ifPresent(this::sendCode);
    }
}
