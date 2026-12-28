package com.code.backend.service;

import com.code.backend.dto.PasswordResetOtpResponse;
import com.code.backend.dto.PasswordResetRequestResponse;
import com.code.backend.dto.PasswordResetResponse;
import com.code.backend.entity.Company;
import com.code.backend.entity.PasswordResetChallenge;
import com.code.backend.repository.CompanyRepository;
import com.code.backend.repository.PasswordResetChallengeRepository;
import com.code.backend.validation.CompanyPasswordPolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class CompanyPasswordResetService {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(CompanyPasswordResetService.class);
    private static final String GENERIC_MESSAGE =
            "If an account exists for this email, password reset instructions will be sent.";
    private static final String INVALID_RESET_MESSAGE =
            "The reset request is invalid or expired.";
    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final long OTP_VALIDITY_SECONDS = 300;
    private static final long RESEND_COOLDOWN_SECONDS = 60;
    private static final long LOCK_DURATION_SECONDS = 3600;
    private static final long RESET_TOKEN_VALIDITY_SECONDS = 600;
    private static final Pattern RESET_TOKEN_SECRET =
            Pattern.compile("[A-Za-z0-9_-]{43}");

    private final CompanyRepository companyRepository;
    private final PasswordResetChallengeRepository challengeRepository;
    private final CompanyRegistrationRateLimitService rateLimitService;
    private final OtpProtectionService otpProtectionService;
    private final CompanyRegistrationEmailService emailService;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher eventPublisher;

    public CompanyPasswordResetService(
            CompanyRepository companyRepository,
            PasswordResetChallengeRepository challengeRepository,
            CompanyRegistrationRateLimitService rateLimitService,
            OtpProtectionService otpProtectionService,
            CompanyRegistrationEmailService emailService,
            PasswordEncoder passwordEncoder,
            ApplicationEventPublisher eventPublisher) {
        this.companyRepository = companyRepository;
        this.challengeRepository = challengeRepository;
        this.rateLimitService = rateLimitService;
        this.otpProtectionService = otpProtectionService;
        this.emailService = emailService;
        this.passwordEncoder = passwordEncoder;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public PasswordResetRequestResponse requestReset(
            String email,
            String clientIp) {
        String normalizedEmail = normalizeEmail(email);
        String resetRequestId = UUID.randomUUID().toString();
        if (!rateLimitService.recordPasswordResetAndCheck(
                normalizedEmail,
                clientIp)) {
            return new PasswordResetRequestResponse(
                    GENERIC_MESSAGE,
                    resetRequestId
            );
        }

        Optional<Company> company =
                companyRepository.findByNormalizedEmail(normalizedEmail);
        if (company.isPresent()) {
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            String otp = otpProtectionService.generateOtp();
            PasswordResetChallenge challenge =
                    new PasswordResetChallenge();
            challenge.setResetRequestId(resetRequestId);
            challenge.setCompany(company.get());
            challenge.setEmail(normalizedEmail);
            challenge.setOtpHmac(otpProtectionService.calculateHmac(
                    resetRequestId,
                    normalizedEmail,
                    otp
            ));
            challenge.setOtpExpiresAt(
                    now.plusSeconds(OTP_VALIDITY_SECONDS));
            challenge.setResendAvailableAt(
                    now.plusSeconds(RESEND_COOLDOWN_SECONDS));
            challenge.setFailedAttempts(0);
            challenge.setStatus(PasswordResetChallenge.Status.PENDING);
            challenge.setCreatedAt(now);
            challengeRepository.save(challenge);

            try {
                emailService.sendPasswordResetOtp(normalizedEmail, otp);
            } catch (MailException exception) {
                challenge.setStatus(PasswordResetChallenge.Status.INVALIDATED);
                challenge.setOtpHmac(null);
                challenge.setOtpExpiresAt(null);
                challenge.setResendAvailableAt(null);
                LOGGER.error(
                        "Password-reset OTP email delivery failed ({})",
                        exception.getClass().getSimpleName()
                );
            }
        }

        return new PasswordResetRequestResponse(
                GENERIC_MESSAGE,
                resetRequestId
        );
    }

    @Transactional
    public PasswordResetOtpResponse verifyOtp(
            String resetRequestId,
            String otp) {
        PasswordResetChallenge challenge = challengeRepository
                .findByIdForUpdate(resetRequestId)
                .orElse(null);

        if (challenge == null
                || challenge.getStatus()
                        != PasswordResetChallenge.Status.PENDING) {
            return invalidOtpResponse();
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        if (challenge.getLockedUntil() != null
                && challenge.getLockedUntil().isAfter(now)) {
            return invalidOtpResponse();
        }
        if (challenge.getOtpExpiresAt() == null
                || !challenge.getOtpExpiresAt().isAfter(now)) {
            return invalidOtpResponse();
        }

        if (!otpProtectionService.matches(
                challenge.getOtpHmac(),
                resetRequestId,
                challenge.getEmail(),
                otp)) {
            int failedAttempts = challenge.getFailedAttempts() + 1;
            challenge.setFailedAttempts(failedAttempts);
            if (failedAttempts >= MAX_FAILED_ATTEMPTS) {
                challenge.setLockedUntil(
                        now.plusSeconds(LOCK_DURATION_SECONDS));
            }
            return invalidOtpResponse();
        }

        String resetToken =
                otpProtectionService.generateResetToken(resetRequestId);
        challenge.setStatus(PasswordResetChallenge.Status.VERIFIED);
        challenge.setOtpVerifiedAt(now);
        challenge.setOtpHmac(null);
        challenge.setOtpExpiresAt(null);
        challenge.setResendAvailableAt(null);
        challenge.setResetTokenHmac(
                otpProtectionService.calculateResetTokenHmac(
                        resetRequestId,
                        challenge.getEmail(),
                        resetToken
                )
        );
        challenge.setResetTokenExpiresAt(
                now.plusSeconds(RESET_TOKEN_VALIDITY_SECONDS));

        return new PasswordResetOtpResponse(
                true,
                "OTP verified. Use the reset token to set a new password.",
                resetToken
        );
    }

    @Transactional
    public PasswordResetRequestResponse resendOtp(
            String resetRequestId,
            String clientIp) {
        PasswordResetChallenge challenge = challengeRepository
                .findByIdForUpdate(resetRequestId)
                .orElse(null);
        String rateLimitEmail = challenge == null
                ? "unknown-reset-id:" + resetRequestId
                : challenge.getEmail();
        boolean withinRateLimit =
                rateLimitService.recordPasswordResetAndCheck(
                        rateLimitEmail,
                        clientIp
                );
        if (challenge == null) {
            return genericResetResponse(resetRequestId);
        }
        if (challenge.getStatus() != PasswordResetChallenge.Status.PENDING) {
            return genericResetResponse(resetRequestId);
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        if (challenge.getLockedUntil() != null
                && challenge.getLockedUntil().isAfter(now)) {
            return genericResetResponse(resetRequestId);
        }
        if (challenge.getOtpExpiresAt() == null
                || !challenge.getOtpExpiresAt().isAfter(now)) {
            return genericResetResponse(resetRequestId);
        }
        if (challenge.getResendAvailableAt() != null
                && challenge.getResendAvailableAt().isAfter(now)) {
            return genericResetResponse(resetRequestId);
        }
        if (!withinRateLimit) {
            return genericResetResponse(resetRequestId);
        }

        String otp = otpProtectionService.generateOtp();
        challenge.setOtpHmac(otpProtectionService.calculateHmac(
                resetRequestId,
                challenge.getEmail(),
                otp
        ));
        challenge.setOtpExpiresAt(now.plusSeconds(OTP_VALIDITY_SECONDS));
        challenge.setResendAvailableAt(
                now.plusSeconds(RESEND_COOLDOWN_SECONDS));

        try {
            emailService.sendPasswordResetOtp(challenge.getEmail(), otp);
        } catch (MailException exception) {
            LOGGER.error(
                    "Password-reset OTP resend failed ({})",
                    exception.getClass().getSimpleName()
            );
        }

        return genericResetResponse(resetRequestId);
    }

    @Transactional
    public PasswordResetResponse resetPassword(
            String resetToken,
            String newPassword,
            String confirmPassword) {
        CompanyPasswordPolicy.validate(newPassword, confirmPassword);
        String resetRequestId = extractResetRequestId(resetToken);

        Long companyId = challengeRepository
                .findCompanyIdByResetRequestId(resetRequestId)
                .orElseThrow(this::invalidResetRequest);
        Company company = companyRepository.findByIdForUpdate(companyId)
                .orElseThrow(() -> invalidResetRequest());
        PasswordResetChallenge challenge =
                challengeRepository.findByIdForUpdate(resetRequestId)
                        .orElseThrow(() -> invalidResetRequest());

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        if (challenge.getStatus() != PasswordResetChallenge.Status.VERIFIED
                || challenge.getResetTokenExpiresAt() == null
                || !challenge.getResetTokenExpiresAt().isAfter(now)
                || !otpProtectionService.matchesResetToken(
                        challenge.getResetTokenHmac(),
                        resetRequestId,
                        challenge.getEmail(),
                        resetToken)) {
            throw invalidResetRequest();
        }

        company.setPassword(passwordEncoder.encode(newPassword));
        company.setTokenVersion(
                (company.getTokenVersion() == null
                        ? 0L
                        : company.getTokenVersion()) + 1L
        );

        challenge.setStatus(PasswordResetChallenge.Status.COMPLETED);
        challenge.setCompletedAt(now);
        challenge.setOtpHmac(null);
        challenge.setOtpExpiresAt(null);
        challenge.setResendAvailableAt(null);
        challenge.setResetTokenHmac(null);
        challenge.setResetTokenExpiresAt(null);

        challengeRepository.invalidateOtherChallenges(
                companyId,
                resetRequestId,
                List.of(
                        PasswordResetChallenge.Status.PENDING,
                        PasswordResetChallenge.Status.VERIFIED
                ),
                PasswordResetChallenge.Status.INVALIDATED
        );

        eventPublisher.publishEvent(new CompanyPasswordChangedEvent(
                company.getCompanyId(),
                company.getEmail()
        ));

        return new PasswordResetResponse(
                "Password reset successfully. Log in using your new password."
        );
    }

    private String extractResetRequestId(String resetToken) {
        if (resetToken == null || resetToken.length() > 100) {
            throw invalidResetRequest();
        }
        int separator = resetToken.indexOf('.');
        if (separator <= 0
                || separator != resetToken.lastIndexOf('.')
                || !RESET_TOKEN_SECRET.matcher(
                        resetToken.substring(separator + 1)).matches()) {
            throw invalidResetRequest();
        }
        String resetRequestId = resetToken.substring(0, separator);
        try {
            if (!UUID.fromString(resetRequestId).toString()
                    .equals(resetRequestId)) {
                throw invalidResetRequest();
            }
        } catch (IllegalArgumentException exception) {
            throw invalidResetRequest();
        }
        return resetRequestId;
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private CompanyRegistrationException invalidResetRequest() {
        return new CompanyRegistrationException(
                HttpStatus.BAD_REQUEST,
                INVALID_RESET_MESSAGE
        );
    }

    private PasswordResetOtpResponse invalidOtpResponse() {
        return new PasswordResetOtpResponse(
                false,
                INVALID_RESET_MESSAGE,
                null
        );
    }

    private PasswordResetRequestResponse genericResetResponse(
            String resetRequestId) {
        return new PasswordResetRequestResponse(
                GENERIC_MESSAGE,
                resetRequestId
        );
    }
}
