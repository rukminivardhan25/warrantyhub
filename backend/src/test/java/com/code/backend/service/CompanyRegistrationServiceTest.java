package com.code.backend.service;

import com.code.backend.dto.CompanyRegistrationChallengeResponse;
import com.code.backend.dto.CompanyRegistrationOtpResponse;
import com.code.backend.dto.CompanyResponse;
import com.code.backend.entity.Company;
import com.code.backend.entity.PendingCompanyRegistration;
import com.code.backend.repository.CompanyRepository;
import com.code.backend.repository.PendingCompanyRegistrationRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Optional;

import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class CompanyRegistrationServiceTest {

    private static final String TEST_SECRET =
            Base64.getEncoder().encodeToString(new byte[32]);

    @Test
    void initiationStoresOnlyOtpHmacAndReturnsNoOtp() {
        CompanyRepository companyRepository = mock(CompanyRepository.class);
        PendingCompanyRegistrationRepository registrationRepository =
                mock(PendingCompanyRegistrationRepository.class);
        CompanyService companyService = mock(CompanyService.class);
        CompanyRegistrationEmailService emailService =
                mock(CompanyRegistrationEmailService.class);
        CompanyRegistrationRateLimitService rateLimitService =
                mock(CompanyRegistrationRateLimitService.class);
        OtpProtectionService otpProtectionService =
                new OtpProtectionService(TEST_SECRET);

        when(rateLimitService.recordAndCheck(
                "owner@example.com",
                "127.0.0.1"
        )).thenReturn(true);
        when(companyRepository.existsByEmail("owner@example.com"))
                .thenReturn(false);
        when(registrationRepository.save(any()))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CompanyRegistrationService service = new CompanyRegistrationService(
                companyRepository,
                registrationRepository,
                companyService,
                emailService,
                rateLimitService,
                otpProtectionService,
                72
        );

        CompanyRegistrationChallengeResponse response = service.initiate(
                "Example Company",
                " Owner@Example.COM ",
                null,
                "device-a",
                "127.0.0.1"
        );

        ArgumentCaptor<String> otpCaptor =
                ArgumentCaptor.forClass(String.class);
        verify(emailService).sendOtp(eq("owner@example.com"), otpCaptor.capture());
        verify(registrationRepository).save(any());
        verifyNoInteractions(companyService);
        assertNotNull(response.registrationId());
        assertFalse(response.toString().contains(otpCaptor.getValue()));
        assertTrue(otpCaptor.getValue().matches("[0-9]{8}"));
    }

    @Test
    void correctOtpVerifiesChallengeAndInvalidatesOtp() {
        CompanyRepository companyRepository = mock(CompanyRepository.class);
        PendingCompanyRegistrationRepository registrationRepository =
                mock(PendingCompanyRegistrationRepository.class);
        CompanyService companyService = mock(CompanyService.class);
        CompanyRegistrationEmailService emailService =
                mock(CompanyRegistrationEmailService.class);
        CompanyRegistrationRateLimitService rateLimitService =
                mock(CompanyRegistrationRateLimitService.class);
        OtpProtectionService otpProtectionService =
                new OtpProtectionService(TEST_SECRET);

        PendingCompanyRegistration registration = pendingRegistration(
                otpProtectionService,
                "challenge-id",
                "owner@example.com",
                "12345678"
        );
        when(registrationRepository.findByIdForUpdate("challenge-id"))
                .thenReturn(Optional.of(registration));

        CompanyRegistrationService service = new CompanyRegistrationService(
                companyRepository,
                registrationRepository,
                companyService,
                emailService,
                rateLimitService,
                otpProtectionService,
                72
        );

        CompanyRegistrationOtpResponse result =
                service.verifyOtp("challenge-id", "12345678", "device-a");

        assertTrue(result.verified());
        assertEquals(
                PendingCompanyRegistration.Status.VERIFIED,
                registration.getStatus()
        );
        assertNull(registration.getOtpHmac());
    }

    @Test
    void failedAttemptsSurviveResendingOtp() {
        CompanyRepository companyRepository = mock(CompanyRepository.class);
        PendingCompanyRegistrationRepository registrationRepository =
                mock(PendingCompanyRegistrationRepository.class);
        CompanyService companyService = mock(CompanyService.class);
        CompanyRegistrationEmailService emailService =
                mock(CompanyRegistrationEmailService.class);
        CompanyRegistrationRateLimitService rateLimitService =
                mock(CompanyRegistrationRateLimitService.class);
        OtpProtectionService otpProtectionService =
                new OtpProtectionService(TEST_SECRET);

        PendingCompanyRegistration registration = pendingRegistration(
                otpProtectionService,
                "challenge-id",
                "owner@example.com",
                "12345678"
        );
        registration.setFailedAttempts(2);
        registration.setResendAvailableAt(
                LocalDateTime.now(ZoneOffset.UTC).minusSeconds(1));
        when(registrationRepository.findByIdForUpdate("challenge-id"))
                .thenReturn(Optional.of(registration));
        when(rateLimitService.recordAndCheck(
                "owner@example.com",
                "127.0.0.1"
        )).thenReturn(true);

        CompanyRegistrationService service = new CompanyRegistrationService(
                companyRepository,
                registrationRepository,
                companyService,
                emailService,
                rateLimitService,
                otpProtectionService,
                72
        );

        service.resendOtp("challenge-id", "device-a", "127.0.0.1");

        assertEquals(2, registration.getFailedAttempts());
        assertFalse(otpProtectionService.matches(
                registration.getOtpHmac(),
                "challenge-id",
                "owner@example.com",
                "12345678"
        ));
    }

    @Test
    void fifthIncorrectOtpLocksOnlyTheChallenge() {
        CompanyRepository companyRepository = mock(CompanyRepository.class);
        PendingCompanyRegistrationRepository registrationRepository =
                mock(PendingCompanyRegistrationRepository.class);
        CompanyService companyService = mock(CompanyService.class);
        CompanyRegistrationEmailService emailService =
                mock(CompanyRegistrationEmailService.class);
        CompanyRegistrationRateLimitService rateLimitService =
                mock(CompanyRegistrationRateLimitService.class);
        OtpProtectionService otpProtectionService =
                new OtpProtectionService(TEST_SECRET);

        PendingCompanyRegistration registration = pendingRegistration(
                otpProtectionService,
                "challenge-id",
                "owner@example.com",
                "12345678"
        );
        when(registrationRepository.findByIdForUpdate("challenge-id"))
                .thenReturn(Optional.of(registration));

        CompanyRegistrationService service = new CompanyRegistrationService(
                companyRepository,
                registrationRepository,
                companyService,
                emailService,
                rateLimitService,
                otpProtectionService,
                72
        );

        CompanyRegistrationOtpResponse result = null;
        for (int attempt = 0; attempt < 5; attempt++) {
            result = service.verifyOtp(
                    "challenge-id",
                    "00000000",
                    "device-a"
            );
        }

        assertNotNull(result);
        assertTrue(result.locked());
        assertEquals(5, registration.getFailedAttempts());
        assertNotNull(registration.getLockedUntil());
    }

    @Test
    void completionCreatesCompanyOnlyAfterVerification() {
        CompanyRepository companyRepository = mock(CompanyRepository.class);
        PendingCompanyRegistrationRepository registrationRepository =
                mock(PendingCompanyRegistrationRepository.class);
        CompanyService companyService = mock(CompanyService.class);
        CompanyRegistrationEmailService emailService =
                mock(CompanyRegistrationEmailService.class);
        CompanyRegistrationRateLimitService rateLimitService =
                mock(CompanyRegistrationRateLimitService.class);
        OtpProtectionService otpProtectionService =
                new OtpProtectionService(TEST_SECRET);

        PendingCompanyRegistration registration = pendingRegistration(
                otpProtectionService,
                "challenge-id",
                "owner@example.com",
                "12345678"
        );
        registration.setStatus(PendingCompanyRegistration.Status.VERIFIED);
        registration.setOtpHmac(null);
        registration.setOtpExpiresAt(null);
        when(registrationRepository.findByIdForUpdate("challenge-id"))
                .thenReturn(Optional.of(registration));
        when(companyRepository.existsByEmail("owner@example.com"))
                .thenReturn(false);
        Company savedCompany = mock(Company.class);
        when(savedCompany.getCompanyId()).thenReturn(12L);
        when(savedCompany.getCompanyName()).thenReturn("Example Company");
        when(savedCompany.getEmail()).thenReturn("owner@example.com");
        when(savedCompany.getContactNumber()).thenReturn(null);
        when(companyService.registerCompany(any(Company.class)))
                .thenReturn(savedCompany);

        CompanyRegistrationService service = new CompanyRegistrationService(
                companyRepository,
                registrationRepository,
                companyService,
                emailService,
                rateLimitService,
                otpProtectionService,
                72
        );

        CompanyResponse response = service.complete(
                "challenge-id",
                "StrongPass1!",
                "StrongPass1!",
                "device-a"
        );

        verify(companyService).registerCompany(any(Company.class));
        assertEquals(12L, response.companyId());
        assertEquals(
                PendingCompanyRegistration.Status.COMPLETED,
                registration.getStatus()
        );
        assertNull(registration.getOtpHmac());
    }

    private PendingCompanyRegistration pendingRegistration(
            OtpProtectionService otpProtectionService,
            String registrationId,
            String email,
            String otp) {
        PendingCompanyRegistration registration =
                new PendingCompanyRegistration();
        registration.setRegistrationId(registrationId);
        registration.setEmail(email);
        registration.setClientId("device-a");
        registration.setClientIp("127.0.0.1");
        registration.setStatus(PendingCompanyRegistration.Status.PENDING);
        registration.setOtpHmac(otpProtectionService.calculateHmac(
                registrationId,
                email,
                otp
        ));
        registration.setOtpExpiresAt(
                LocalDateTime.now(ZoneOffset.UTC).plusMinutes(2));
        registration.setResendAvailableAt(
                LocalDateTime.now(ZoneOffset.UTC).plusMinutes(2));
        return registration;
    }
}
