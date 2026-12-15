package com.code.backend.service;

import com.code.backend.dto.CompanyRegistrationChallengeResponse;
import com.code.backend.dto.CompanyRegistrationOtpResponse;
import com.code.backend.dto.CompanyResponse;
import com.code.backend.entity.Company;
import com.code.backend.entity.PendingCompanyRegistration;
import com.code.backend.repository.CompanyRepository;
import com.code.backend.repository.PendingCompanyRegistrationRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.UUID;

@Service
public class CompanyRegistrationService {

    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final long OTP_VALIDITY_SECONDS = 60;
    private static final long RESEND_COOLDOWN_SECONDS = 60;
    private static final long LOCK_DURATION_SECONDS = 3600;

    private final CompanyRepository companyRepository;
    private final PendingCompanyRegistrationRepository registrationRepository;
    private final CompanyService companyService;
    private final CompanyRegistrationEmailService emailService;
    private final CompanyRegistrationRateLimitService rateLimitService;
    private final OtpProtectionService otpProtectionService;
    private final int passwordByteLimit;

    public CompanyRegistrationService(
            CompanyRepository companyRepository,
            PendingCompanyRegistrationRepository registrationRepository,
            CompanyService companyService,
            CompanyRegistrationEmailService emailService,
            CompanyRegistrationRateLimitService rateLimitService,
            OtpProtectionService otpProtectionService,
            @Value("${warrantyhub.registration.bcrypt-max-bytes:72}")
            int passwordByteLimit) {
        this.companyRepository = companyRepository;
        this.registrationRepository = registrationRepository;
        this.companyService = companyService;
        this.emailService = emailService;
        this.rateLimitService = rateLimitService;
        this.otpProtectionService = otpProtectionService;
        this.passwordByteLimit = passwordByteLimit;
    }

    @Transactional
    public CompanyRegistrationChallengeResponse initiate(
            String companyName,
            String email,
            String contactNumber,
            String clientId,
            String clientIp) {
        String normalizedEmail = normalizeEmail(email);
        String normalizedClientId = validateClientId(clientId);

        if (!rateLimitService.recordAndCheck(normalizedEmail, clientIp)) {
            throw new CompanyRegistrationException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Registration email limit reached. Try again later.");
        }

        if (companyRepository.existsByEmail(normalizedEmail)) {
            throw new CompanyRegistrationException(
                    HttpStatus.CONFLICT,
                    "A company is already registered with this email.");
        }

        String registrationId = UUID.randomUUID().toString();
        String otp = otpProtectionService.generateOtp();
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        PendingCompanyRegistration registration =
                new PendingCompanyRegistration();
        registration.setRegistrationId(registrationId);
        registration.setCompanyName(companyName.trim());
        registration.setEmail(normalizedEmail);
        registration.setContactNumber(
                contactNumber == null || contactNumber.isBlank()
                        ? null
                        : contactNumber.trim()
        );
        registration.setOtpHmac(
                otpProtectionService.calculateHmac(
                        registrationId,
                        normalizedEmail,
                        otp
                )
        );
        registration.setOtpExpiresAt(now.plusSeconds(OTP_VALIDITY_SECONDS));
        registration.setResendAvailableAt(
                now.plusSeconds(RESEND_COOLDOWN_SECONDS));
        registration.setFailedAttempts(0);
        registration.setClientId(normalizedClientId);
        registration.setClientIp(clientIp);
        registration.setCreatedAt(now);
        registration.setStatus(PendingCompanyRegistration.Status.PENDING);

        registrationRepository.save(registration);
        sendOtp(normalizedEmail, otp);

        return new CompanyRegistrationChallengeResponse(
                "Registration challenge created.",
                registrationId,
                "Check your email for the 8-digit verification code."
        );
    }

    @Transactional
    public CompanyRegistrationOtpResponse verifyOtp(
            String registrationId,
            String otp,
            String clientId) {
        PendingCompanyRegistration registration =
                getRegistrationForUpdate(registrationId, clientId);
        requirePending(registration);

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        if (isLocked(registration, now)) {
            return new CompanyRegistrationOtpResponse(
                    false,
                    true,
                    "This registration challenge is locked for one hour."
            );
        }

        if (registration.getLockedUntil() != null) {
            registration.setLockedUntil(null);
            registration.setFailedAttempts(0);
        }

        if (registration.getOtpExpiresAt() == null
                || !registration.getOtpExpiresAt().isAfter(now)) {
            return new CompanyRegistrationOtpResponse(
                    false,
                    false,
                    "The OTP has expired. Request a new code."
            );
        }

        if (!otpProtectionService.matches(
                registration.getOtpHmac(),
                registration.getRegistrationId(),
                registration.getEmail(),
                otp)) {
            int attempts = registration.getFailedAttempts() + 1;
            registration.setFailedAttempts(attempts);
            if (attempts >= MAX_FAILED_ATTEMPTS) {
                registration.setLockedUntil(
                        now.plusSeconds(LOCK_DURATION_SECONDS));
                return new CompanyRegistrationOtpResponse(
                        false,
                        true,
                        "Too many incorrect attempts. This challenge is locked for one hour."
                );
            }
            return new CompanyRegistrationOtpResponse(
                    false,
                    false,
                    "The OTP is incorrect."
            );
        }

        registration.setStatus(PendingCompanyRegistration.Status.VERIFIED);
        registration.setVerifiedAt(now);
        registration.setOtpHmac(null);
        registration.setOtpExpiresAt(null);
        registration.setResendAvailableAt(null);

        return new CompanyRegistrationOtpResponse(
                true,
                false,
                "Email verified. Set a password to complete registration."
        );
    }

    @Transactional
    public CompanyRegistrationChallengeResponse resendOtp(
            String registrationId,
            String clientId,
            String clientIp) {
        PendingCompanyRegistration registration =
                getRegistrationForUpdate(registrationId, clientId);
        requirePending(registration);

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        if (isLocked(registration, now)) {
            throw new CompanyRegistrationException(
                    HttpStatus.LOCKED,
                    "This registration challenge is locked for one hour.");
        }
        if (registration.getLockedUntil() != null) {
            registration.setLockedUntil(null);
            registration.setFailedAttempts(0);
        }
        if (registration.getResendAvailableAt() != null
                && registration.getResendAvailableAt().isAfter(now)) {
            throw new CompanyRegistrationException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "A new OTP can be requested after the resend cooldown.");
        }
        if (!rateLimitService.recordAndCheck(
                registration.getEmail(),
                clientIp)) {
            throw new CompanyRegistrationException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "OTP sending limit reached. Try again later.");
        }

        String otp = otpProtectionService.generateOtp();
        registration.setOtpHmac(
                otpProtectionService.calculateHmac(
                        registrationId,
                        registration.getEmail(),
                        otp
                )
        );
        registration.setOtpExpiresAt(now.plusSeconds(OTP_VALIDITY_SECONDS));
        registration.setResendAvailableAt(
                now.plusSeconds(RESEND_COOLDOWN_SECONDS));
        emailServiceSend(registration.getEmail(), otp);

        return new CompanyRegistrationChallengeResponse(
                "A new verification code was sent.",
                registrationId,
                "Use the newest 8-digit code in your email."
        );
    }

    @Transactional
    public CompanyResponse complete(
            String registrationId,
            String password,
            String confirmPassword,
            String clientId) {
        if (!password.equals(confirmPassword)) {
            throw new CompanyRegistrationException(
                    HttpStatus.BAD_REQUEST,
                    "Password and confirmation do not match.");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length
                > passwordByteLimit) {
            throw new CompanyRegistrationException(
                    HttpStatus.BAD_REQUEST,
                    "Password exceeds the supported BCrypt length.");
        }

        PendingCompanyRegistration registration =
                getRegistrationForUpdate(registrationId, clientId);
        if (registration.getStatus()
                != PendingCompanyRegistration.Status.VERIFIED) {
            throw new CompanyRegistrationException(
                    HttpStatus.CONFLICT,
                    "Verify the email before completing registration.");
        }
        if (companyRepository.existsByEmail(registration.getEmail())) {
            throw new CompanyRegistrationException(
                    HttpStatus.CONFLICT,
                    "A company is already registered with this email.");
        }

        Company company = new Company();
        company.setCompanyName(registration.getCompanyName());
        company.setEmail(registration.getEmail());
        company.setContactNumber(registration.getContactNumber());
        company.setPassword(password);

        Company savedCompany;
        try {
            savedCompany = companyService.registerCompany(company);
        } catch (IllegalArgumentException exception) {
            throw new CompanyRegistrationException(
                    HttpStatus.CONFLICT,
                    "A company is already registered with this email.");
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        registration.setStatus(PendingCompanyRegistration.Status.COMPLETED);
        registration.setCompletedAt(now);
        registration.setOtpHmac(null);
        registration.setOtpExpiresAt(null);
        registration.setResendAvailableAt(null);

        return new CompanyResponse(
                savedCompany.getCompanyId(),
                savedCompany.getCompanyName(),
                savedCompany.getEmail(),
                savedCompany.getContactNumber(),
                "Company registration completed successfully"
        );
    }

    private PendingCompanyRegistration getRegistrationForUpdate(
            String registrationId,
            String clientId) {
        String normalizedClientId = validateClientId(clientId);
        PendingCompanyRegistration registration =
                registrationRepository.findByIdForUpdate(registrationId)
                        .orElseThrow(() -> new CompanyRegistrationException(
                                HttpStatus.NOT_FOUND,
                                "Registration challenge was not found."));
        if (!registration.getClientId().equals(normalizedClientId)) {
            throw new CompanyRegistrationException(
                    HttpStatus.NOT_FOUND,
                    "Registration challenge was not found.");
        }
        return registration;
    }

    private void requirePending(PendingCompanyRegistration registration) {
        if (registration.getStatus()
                != PendingCompanyRegistration.Status.PENDING) {
            throw new CompanyRegistrationException(
                    HttpStatus.CONFLICT,
                    "This registration challenge is no longer active.");
        }
    }

    private boolean isLocked(
            PendingCompanyRegistration registration,
            LocalDateTime now) {
        return registration.getLockedUntil() != null
                && registration.getLockedUntil().isAfter(now);
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String validateClientId(String clientId) {
        if (clientId == null
                || !clientId.matches("[A-Za-z0-9._:-]{1,100}")) {
            throw new CompanyRegistrationException(
                    HttpStatus.BAD_REQUEST,
                    "A valid X-Client-Id header is required.");
        }
        return clientId;
    }

    private void sendOtp(String email, String otp) {
        emailServiceSend(email, otp);
    }

    private void emailServiceSend(String email, String otp) {
        try {
            emailService.sendOtp(email, otp);
        } catch (MailException exception) {
            throw new CompanyRegistrationException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Verification email could not be sent. Please try again later.");
        }
    }
}
