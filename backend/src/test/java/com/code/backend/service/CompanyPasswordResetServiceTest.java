package com.code.backend.service;

import com.code.backend.dto.PasswordResetOtpResponse;
import com.code.backend.dto.PasswordResetRequestResponse;
import com.code.backend.dto.PasswordResetResponse;
import com.code.backend.entity.Company;
import com.code.backend.entity.PasswordResetChallenge;
import com.code.backend.repository.CompanyRepository;
import com.code.backend.repository.PasswordResetChallengeRepository;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CompanyPasswordResetServiceTest {

    private static final String TEST_SECRET =
            Base64.getEncoder().encodeToString(new byte[32]);
    private static final String EMAIL = "owner@example.com";
    private static final String REQUEST_ID =
            "c16652e3-7ae4-41bf-9691-8c7023f95a93";

    @Test
    void requestResponseIsGenericAndNeverContainsOtp() {
        CompanyRepository companyRepository = mock(CompanyRepository.class);
        PasswordResetChallengeRepository challengeRepository =
                mock(PasswordResetChallengeRepository.class);
        CompanyRegistrationRateLimitService rateLimitService =
                mock(CompanyRegistrationRateLimitService.class);
        OtpProtectionService otpProtectionService =
                new OtpProtectionService(TEST_SECRET);
        CompanyRegistrationEmailService emailService =
                mock(CompanyRegistrationEmailService.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        ApplicationEventPublisher eventPublisher =
                mock(ApplicationEventPublisher.class);
        Company company = mock(Company.class);

        when(rateLimitService.recordPasswordResetAndCheck(
                EMAIL,
                "127.0.0.1"
        )).thenReturn(true);
        when(companyRepository.findByNormalizedEmail(EMAIL))
                .thenReturn(Optional.of(company));
        when(challengeRepository.save(any()))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CompanyPasswordResetService service = new CompanyPasswordResetService(
                companyRepository,
                challengeRepository,
                rateLimitService,
                otpProtectionService,
                emailService,
                passwordEncoder,
                eventPublisher
        );

        PasswordResetRequestResponse response = service.requestReset(
                " Owner@Example.COM ",
                "127.0.0.1"
        );

        var otpCaptor = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(emailService).sendPasswordResetOtp(
                eq(EMAIL),
                otpCaptor.capture()
        );
        var challengeCaptor =
                org.mockito.ArgumentCaptor.forClass(
                        PasswordResetChallenge.class);
        verify(challengeRepository).save(challengeCaptor.capture());

        assertEquals(
                "If an account exists for this email, password reset instructions will be sent.",
                response.message()
        );
        assertNotNull(response.resetRequestId());
        assertFalse(response.toString().contains(otpCaptor.getValue()));
        assertTrue(otpProtectionService.matches(
                challengeCaptor.getValue().getOtpHmac(),
                response.resetRequestId(),
                EMAIL,
                otpCaptor.getValue()
        ));
    }

    @Test
    void unknownEmailReceivesSameGenericResponseWithoutChallengeOrEmail() {
        CompanyRepository companyRepository = mock(CompanyRepository.class);
        PasswordResetChallengeRepository challengeRepository =
                mock(PasswordResetChallengeRepository.class);
        CompanyRegistrationRateLimitService rateLimitService =
                mock(CompanyRegistrationRateLimitService.class);
        OtpProtectionService otpProtectionService =
                new OtpProtectionService(TEST_SECRET);
        CompanyRegistrationEmailService emailService =
                mock(CompanyRegistrationEmailService.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        ApplicationEventPublisher eventPublisher =
                mock(ApplicationEventPublisher.class);

        when(rateLimitService.recordPasswordResetAndCheck(
                EMAIL,
                "127.0.0.1"
        )).thenReturn(true);
        when(companyRepository.findByNormalizedEmail(EMAIL))
                .thenReturn(Optional.empty());

        CompanyPasswordResetService service = new CompanyPasswordResetService(
                companyRepository,
                challengeRepository,
                rateLimitService,
                otpProtectionService,
                emailService,
                passwordEncoder,
                eventPublisher
        );

        PasswordResetRequestResponse response = service.requestReset(
                EMAIL,
                "127.0.0.1"
        );

        assertEquals(
                "If an account exists for this email, password reset instructions will be sent.",
                response.message()
        );
        assertNotNull(response.resetRequestId());
        verify(challengeRepository, never()).save(any());
        verify(emailService, never()).sendPasswordResetOtp(any(), any());
    }

    @Test
    void correctOtpReturnsOneTimeResetTokenAndConsumesOtp() {
        CompanyRepository companyRepository = mock(CompanyRepository.class);
        PasswordResetChallengeRepository challengeRepository =
                mock(PasswordResetChallengeRepository.class);
        CompanyRegistrationRateLimitService rateLimitService =
                mock(CompanyRegistrationRateLimitService.class);
        OtpProtectionService otpProtectionService =
                new OtpProtectionService(TEST_SECRET);
        CompanyRegistrationEmailService emailService =
                mock(CompanyRegistrationEmailService.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        ApplicationEventPublisher eventPublisher =
                mock(ApplicationEventPublisher.class);

        PasswordResetChallenge challenge = pendingChallenge(
                otpProtectionService,
                "12345678"
        );
        when(challengeRepository.findByIdForUpdate(REQUEST_ID))
                .thenReturn(Optional.of(challenge));
        CompanyPasswordResetService service = new CompanyPasswordResetService(
                companyRepository,
                challengeRepository,
                rateLimitService,
                otpProtectionService,
                emailService,
                passwordEncoder,
                eventPublisher
        );

        PasswordResetOtpResponse response =
                service.verifyOtp(REQUEST_ID, "12345678");

        assertTrue(response.verified());
        assertNotNull(response.resetToken());
        assertTrue(otpProtectionService.matchesResetToken(
                challenge.getResetTokenHmac(),
                REQUEST_ID,
                EMAIL,
                response.resetToken()
        ));
        assertEquals(PasswordResetChallenge.Status.VERIFIED, challenge.getStatus());
        assertNull(challenge.getOtpHmac());
    }

    @Test
    void fifthIncorrectOtpLocksChallengeWithoutResettingAttempts() {
        CompanyRepository companyRepository = mock(CompanyRepository.class);
        PasswordResetChallengeRepository challengeRepository =
                mock(PasswordResetChallengeRepository.class);
        CompanyRegistrationRateLimitService rateLimitService =
                mock(CompanyRegistrationRateLimitService.class);
        OtpProtectionService otpProtectionService =
                new OtpProtectionService(TEST_SECRET);
        CompanyRegistrationEmailService emailService =
                mock(CompanyRegistrationEmailService.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        ApplicationEventPublisher eventPublisher =
                mock(ApplicationEventPublisher.class);

        PasswordResetChallenge challenge = pendingChallenge(
                otpProtectionService,
                "12345678"
        );
        challenge.setFailedAttempts(3);
        when(challengeRepository.findByIdForUpdate(REQUEST_ID))
                .thenReturn(Optional.of(challenge));
        CompanyPasswordResetService service = new CompanyPasswordResetService(
                companyRepository,
                challengeRepository,
                rateLimitService,
                otpProtectionService,
                emailService,
                passwordEncoder,
                eventPublisher
        );

        PasswordResetOtpResponse fourthAttempt =
                service.verifyOtp(REQUEST_ID, "00000000");
        PasswordResetOtpResponse fifthAttempt =
                service.verifyOtp(REQUEST_ID, "00000000");
        PasswordResetOtpResponse lockedAttempt =
                service.verifyOtp(REQUEST_ID, "12345678");
        PasswordResetOtpResponse unknownId =
                service.verifyOtp("unknown-reset-id", "00000000");

        assertEquals(fourthAttempt, fifthAttempt);
        assertEquals(fifthAttempt, lockedAttempt);
        assertEquals(fourthAttempt, unknownId);
        assertEquals(5, challenge.getFailedAttempts());
        assertNotNull(challenge.getLockedUntil());
        assertTrue(challenge.getLockedUntil().isAfter(
                LocalDateTime.now(ZoneOffset.UTC).plusMinutes(59)));
    }

    @Test
    void resetChangesPasswordOnceInvalidatesChallengesAndConsumesToken() {
        CompanyRepository companyRepository = mock(CompanyRepository.class);
        PasswordResetChallengeRepository challengeRepository =
                mock(PasswordResetChallengeRepository.class);
        CompanyRegistrationRateLimitService rateLimitService =
                mock(CompanyRegistrationRateLimitService.class);
        OtpProtectionService otpProtectionService =
                new OtpProtectionService(TEST_SECRET);
        CompanyRegistrationEmailService emailService =
                mock(CompanyRegistrationEmailService.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        ApplicationEventPublisher eventPublisher =
                mock(ApplicationEventPublisher.class);
        Company company = mock(Company.class);

        String resetToken =
                otpProtectionService.generateResetToken(REQUEST_ID);
        PasswordResetChallenge challenge =
                verifiedChallenge(otpProtectionService, resetToken);
        when(challengeRepository.findCompanyIdByResetRequestId(REQUEST_ID))
                .thenReturn(Optional.of(1L));
        when(companyRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(company));
        when(challengeRepository.findByIdForUpdate(REQUEST_ID))
                .thenReturn(Optional.of(challenge));
        when(company.getCompanyId()).thenReturn(1L);
        when(company.getEmail()).thenReturn(EMAIL);
        when(company.getTokenVersion()).thenReturn(7L);
        when(passwordEncoder.encode("NewPassword@123"))
                .thenReturn("bcrypt-hash");

        CompanyPasswordResetService service = new CompanyPasswordResetService(
                companyRepository,
                challengeRepository,
                rateLimitService,
                otpProtectionService,
                emailService,
                passwordEncoder,
                eventPublisher
        );

        PasswordResetResponse response = service.resetPassword(
                resetToken,
                "NewPassword@123",
                "NewPassword@123"
        );

        assertEquals(
                "Password reset successfully. Log in using your new password.",
                response.message()
        );
        verify(passwordEncoder, times(1)).encode("NewPassword@123");
        verify(company).setPassword("bcrypt-hash");
        verify(company).setTokenVersion(8L);
        assertEquals(
                PasswordResetChallenge.Status.COMPLETED,
                challenge.getStatus()
        );
        assertNull(challenge.getResetTokenHmac());
        verify(challengeRepository).invalidateOtherChallenges(
                eq(1L),
                eq(REQUEST_ID),
                eq(List.of(
                        PasswordResetChallenge.Status.PENDING,
                        PasswordResetChallenge.Status.VERIFIED
                )),
                eq(PasswordResetChallenge.Status.INVALIDATED)
        );
        verify(eventPublisher).publishEvent(any(CompanyPasswordChangedEvent.class));

        org.junit.jupiter.api.Assertions.assertThrows(
                CompanyRegistrationException.class,
                () -> service.resetPassword(
                        resetToken,
                        "NewPassword@123",
                        "NewPassword@123"
                )
        );
        verify(passwordEncoder, times(1)).encode("NewPassword@123");
    }

    @Test
    void resetWithoutVerifiedOtpDoesNotEncodePassword() {
        CompanyRepository companyRepository = mock(CompanyRepository.class);
        PasswordResetChallengeRepository challengeRepository =
                mock(PasswordResetChallengeRepository.class);
        CompanyRegistrationRateLimitService rateLimitService =
                mock(CompanyRegistrationRateLimitService.class);
        OtpProtectionService otpProtectionService =
                new OtpProtectionService(TEST_SECRET);
        CompanyRegistrationEmailService emailService =
                mock(CompanyRegistrationEmailService.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        ApplicationEventPublisher eventPublisher =
                mock(ApplicationEventPublisher.class);

        String resetToken =
                otpProtectionService.generateResetToken(REQUEST_ID);
        PasswordResetChallenge challenge =
                verifiedChallenge(otpProtectionService, resetToken);
        challenge.setStatus(PasswordResetChallenge.Status.PENDING);
        when(challengeRepository.findCompanyIdByResetRequestId(REQUEST_ID))
                .thenReturn(Optional.of(1L));
        when(companyRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(mock(Company.class)));
        when(challengeRepository.findByIdForUpdate(REQUEST_ID))
                .thenReturn(Optional.of(challenge));

        CompanyPasswordResetService service = new CompanyPasswordResetService(
                companyRepository,
                challengeRepository,
                rateLimitService,
                otpProtectionService,
                emailService,
                passwordEncoder,
                eventPublisher
        );

        org.junit.jupiter.api.Assertions.assertThrows(
                CompanyRegistrationException.class,
                () -> service.resetPassword(
                        resetToken,
                        "NewPassword@123",
                        "NewPassword@123"
                )
        );
        verify(passwordEncoder, never()).encode(any());
    }

    @Test
    void resendReplacesOtpAndPreservesFailedAttempts() {
        CompanyRepository companyRepository = mock(CompanyRepository.class);
        PasswordResetChallengeRepository challengeRepository =
                mock(PasswordResetChallengeRepository.class);
        CompanyRegistrationRateLimitService rateLimitService =
                mock(CompanyRegistrationRateLimitService.class);
        OtpProtectionService otpProtectionService =
                new OtpProtectionService(TEST_SECRET);
        CompanyRegistrationEmailService emailService =
                mock(CompanyRegistrationEmailService.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        ApplicationEventPublisher eventPublisher =
                mock(ApplicationEventPublisher.class);

        PasswordResetChallenge challenge = pendingChallenge(
                otpProtectionService,
                "12345678"
        );
        challenge.setFailedAttempts(2);
        challenge.setResendAvailableAt(
                LocalDateTime.now(ZoneOffset.UTC).minusSeconds(1));
        when(challengeRepository.findByIdForUpdate(REQUEST_ID))
                .thenReturn(Optional.of(challenge));
        when(rateLimitService.recordPasswordResetAndCheck(
                EMAIL,
                "127.0.0.1"
        )).thenReturn(true);

        CompanyPasswordResetService service = new CompanyPasswordResetService(
                companyRepository,
                challengeRepository,
                rateLimitService,
                otpProtectionService,
                emailService,
                passwordEncoder,
                eventPublisher
        );

        service.resendOtp(REQUEST_ID, "127.0.0.1");

        var otpCaptor = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(emailService).sendPasswordResetOtp(
                eq(EMAIL),
                otpCaptor.capture()
        );
        assertEquals(2, challenge.getFailedAttempts());
        assertFalse(otpProtectionService.matches(
                challenge.getOtpHmac(),
                REQUEST_ID,
                EMAIL,
                "12345678"
        ));
        assertTrue(otpProtectionService.matches(
                challenge.getOtpHmac(),
                REQUEST_ID,
                EMAIL,
                otpCaptor.getValue()
        ));
    }

    @Test
    void resendBeforeCooldownHasGenericResponseAndDoesNotSendEmail() {
        CompanyRepository companyRepository = mock(CompanyRepository.class);
        PasswordResetChallengeRepository challengeRepository =
                mock(PasswordResetChallengeRepository.class);
        CompanyRegistrationRateLimitService rateLimitService =
                mock(CompanyRegistrationRateLimitService.class);
        OtpProtectionService otpProtectionService =
                new OtpProtectionService(TEST_SECRET);
        CompanyRegistrationEmailService emailService =
                mock(CompanyRegistrationEmailService.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        ApplicationEventPublisher eventPublisher =
                mock(ApplicationEventPublisher.class);
        PasswordResetChallenge challenge = pendingChallenge(
                otpProtectionService,
                "12345678"
        );
        when(challengeRepository.findByIdForUpdate(REQUEST_ID))
                .thenReturn(Optional.of(challenge));
        when(challengeRepository.findByIdForUpdate("unknown-reset-id"))
                .thenReturn(Optional.empty());
        when(rateLimitService.recordPasswordResetAndCheck(
                EMAIL,
                "127.0.0.1"
        )).thenReturn(true);
        when(rateLimitService.recordPasswordResetAndCheck(
                "unknown-reset-id:unknown-reset-id",
                "127.0.0.1"
        )).thenReturn(true);

        CompanyPasswordResetService service = new CompanyPasswordResetService(
                companyRepository,
                challengeRepository,
                rateLimitService,
                otpProtectionService,
                emailService,
                passwordEncoder,
                eventPublisher
        );

        PasswordResetRequestResponse cooldownResponse =
                service.resendOtp(REQUEST_ID, "127.0.0.1");
        PasswordResetRequestResponse unknownResponse =
                service.resendOtp("unknown-reset-id", "127.0.0.1");

        assertEquals(cooldownResponse.message(), unknownResponse.message());
        assertEquals(REQUEST_ID, cooldownResponse.resetRequestId());
        assertEquals("unknown-reset-id", unknownResponse.resetRequestId());
        verify(emailService, never()).sendPasswordResetOtp(any(), any());
    }

    private PasswordResetChallenge pendingChallenge(
            OtpProtectionService otpProtectionService,
            String otp) {
        PasswordResetChallenge challenge = new PasswordResetChallenge();
        challenge.setResetRequestId(REQUEST_ID);
        challenge.setEmail(EMAIL);
        challenge.setOtpHmac(otpProtectionService.calculateHmac(
                REQUEST_ID,
                EMAIL,
                otp
        ));
        challenge.setOtpExpiresAt(
                LocalDateTime.now(ZoneOffset.UTC).plusMinutes(5));
        challenge.setResendAvailableAt(
                LocalDateTime.now(ZoneOffset.UTC).plusMinutes(1));
        challenge.setStatus(PasswordResetChallenge.Status.PENDING);
        return challenge;
    }

    private PasswordResetChallenge verifiedChallenge(
            OtpProtectionService otpProtectionService,
            String resetToken) {
        PasswordResetChallenge challenge =
                pendingChallenge(otpProtectionService, "12345678");
        challenge.setStatus(PasswordResetChallenge.Status.VERIFIED);
        challenge.setResetTokenHmac(
                otpProtectionService.calculateResetTokenHmac(
                        REQUEST_ID,
                        EMAIL,
                        resetToken
                )
        );
        challenge.setResetTokenExpiresAt(
                LocalDateTime.now(ZoneOffset.UTC).plusMinutes(10));
        return challenge;
    }
}
