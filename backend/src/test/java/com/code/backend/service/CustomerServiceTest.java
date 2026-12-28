package com.code.backend.service;

import com.code.backend.dto.CustomerLoginResponse;
import com.code.backend.dto.CustomerOtpChallengeResponse;
import com.code.backend.dto.CustomerRegisterRequest;
import com.code.backend.dto.CustomerRegistrationOtpResponse;
import com.code.backend.dto.CustomerResponse;
import com.code.backend.entity.Customer;
import com.code.backend.entity.CustomerOtpChallenge;
import com.code.backend.entity.PendingCustomerRegistration;
import com.code.backend.repository.CustomerOtpChallengeRepository;
import com.code.backend.repository.CustomerRepository;
import com.code.backend.repository.PendingCustomerRegistrationRepository;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CustomerServiceTest {

    private static final String OTP_HMAC_SECRET =
            Base64.getEncoder().encodeToString(new byte[32]);
    private static final String PASSWORD = "StrongPassword@123";

    @Test
    void registrationRequiresEmailAndMobile() {
        CustomerRegisterRequest request = new CustomerRegisterRequest();
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            Set<String> invalidProperties = validator.validate(request).stream()
                    .map(violation -> violation.getPropertyPath().toString())
                    .collect(java.util.stream.Collectors.toSet());

            assertTrue(invalidProperties.contains("email"));
            assertTrue(invalidProperties.contains("mobileNumber"));
        }
    }

    @Test
    void registrationVerifiesEmailBeforeCreatingCustomerAndHashesPasswordOnce() {
        TestContext context = newContext();
        CustomerRegisterRequest request = registrationRequest();
        AtomicReference<CustomerOtpChallenge> challengeRef =
                new AtomicReference<>();
        AtomicReference<PendingCustomerRegistration> registrationRef =
                new AtomicReference<>();
        AtomicReference<Customer> customerRef = new AtomicReference<>();

        when(context.rateLimitService.recordCustomerEmailOtpAndCheck(
                "a@example.com",
                "127.0.0.1"
        )).thenReturn(true);
        when(context.customerRepository.existsByEmailIgnoreCase("a@example.com"))
                .thenReturn(false);
        when(context.customerRepository.existsByMobileNumber("9876543210"))
                .thenReturn(false);
        when(context.challengeRepository.findActiveByEmailForUpdate("a@example.com"))
                .thenReturn(Optional.empty());
        when(context.pendingRepository.saveAndFlush(
                any(PendingCustomerRegistration.class)
        )).thenAnswer(invocation -> {
            PendingCustomerRegistration registration = invocation.getArgument(0);
            registrationRef.set(registration);
            return registration;
        });
        when(context.challengeRepository.saveAndFlush(
                any(CustomerOtpChallenge.class)
        )).thenAnswer(invocation -> {
            CustomerOtpChallenge challenge = invocation.getArgument(0);
            challengeRef.set(challenge);
            return challenge;
        });
        when(context.challengeRepository.findByIdForUpdate(anyString()))
                .thenAnswer(invocation ->
                        Optional.ofNullable(challengeRef.get()));
        when(context.pendingRepository.findByIdForUpdate(anyString()))
                .thenAnswer(invocation ->
                        Optional.ofNullable(registrationRef.get()));
        when(context.customerRepository.saveAndFlush(any(Customer.class)))
                .thenAnswer(invocation -> {
                    Customer customer = invocation.getArgument(0);
                    customerRef.set(customer);
                    return customer;
                });
        when(context.passwordEncoder.encode(PASSWORD)).thenReturn("bcrypt-hash");

        CustomerRegistrationOtpResponse initiated =
                context.service.requestRegistrationOtp(request, "127.0.0.1");
        CustomerOtpChallenge challenge = challengeRef.get();
        org.mockito.ArgumentCaptor<String> otpCaptor =
                org.mockito.ArgumentCaptor.forClass(String.class);
        verify(context.emailService).sendCustomerRegistrationOtp(
                eq("a@example.com"),
                otpCaptor.capture()
        );
        String sentOtp = otpCaptor.getValue();

        assertTrue(sentOtp.matches("[0-9]{8}"));
        assertTrue(context.otpProtectionService.matches(
                challenge.getOtpHash(),
                initiated.registrationRequestId(),
                "a@example.com",
                sentOtp
        ));
        assertEquals(CustomerOtpChallenge.Status.PENDING, challenge.getStatus());
        assertEquals("a@example.com", challenge.getEmail());
        verify(context.customerRepository, never())
                .saveAndFlush(any(Customer.class));

        context.service.verifyRegistrationOtp(
                initiated.registrationRequestId(),
                sentOtp
        );
        assertEquals(
                PendingCustomerRegistration.Status.VERIFIED,
                registrationRef.get().getStatus()
        );
        assertEquals(CustomerOtpChallenge.Status.VERIFIED, challenge.getStatus());
        assertNull(challenge.getOtpHash());
        verify(context.customerRepository, never())
                .saveAndFlush(any(Customer.class));

        CustomerResponse registered = context.service.completeRegistration(
                initiated.registrationRequestId(),
                PASSWORD,
                PASSWORD
        );

        assertEquals("Customer registered successfully.", registered.getMessage());
        assertEquals("a@example.com", registered.getEmail());
        assertEquals("bcrypt-hash", customerRef.get().getPasswordHash());
        assertEquals(
                PendingCustomerRegistration.Status.COMPLETED,
                registrationRef.get().getStatus()
        );
        assertEquals(CustomerOtpChallenge.Status.COMPLETED, challenge.getStatus());
        verify(context.passwordEncoder, times(1)).encode(PASSWORD);
        verify(context.jwtService, never()).generateToken(any(Customer.class));
    }

    @Test
    void duplicateEmailOrMobileIsRejectedBeforeSendingOtp() {
        TestContext context = newContext();
        when(context.rateLimitService.recordCustomerEmailOtpAndCheck(
                "a@example.com",
                "127.0.0.1"
        )).thenReturn(true);
        when(context.customerRepository.existsByEmailIgnoreCase("a@example.com"))
                .thenReturn(true);

        CustomerOtpException exception = assertThrows(
                CustomerOtpException.class,
                () -> context.service.requestRegistrationOtp(
                        registrationRequest(),
                        "127.0.0.1"
                )
        );

        assertEquals(HttpStatus.CONFLICT, exception.getStatus());
        verify(context.emailService, never())
                .sendCustomerRegistrationOtp(anyString(), anyString());
        verify(context.pendingRepository, never())
                .saveAndFlush(any(PendingCustomerRegistration.class));
    }

    @Test
    void duplicateMobileNumberIsRejectedBeforeSendingOtp() {
        TestContext context = newContext();
        when(context.rateLimitService.recordCustomerEmailOtpAndCheck(
                "a@example.com",
                "127.0.0.1"
        )).thenReturn(true);
        when(context.customerRepository.existsByEmailIgnoreCase("a@example.com"))
                .thenReturn(false);
        when(context.customerRepository.existsByMobileNumber("9876543210"))
                .thenReturn(true);

        CustomerOtpException exception = assertThrows(
                CustomerOtpException.class,
                () -> context.service.requestRegistrationOtp(
                        registrationRequest(),
                        "127.0.0.1"
                )
        );

        assertEquals(HttpStatus.CONFLICT, exception.getStatus());
        verify(context.emailService, never())
                .sendCustomerRegistrationOtp(anyString(), anyString());
    }

    @Test
    void fiveIncorrectOtpsLockChallengeForOneHour() {
        TestContext context = newContext();
        CustomerOtpChallenge challenge =
                pendingChallenge("registration-1", "a@example.com");
        challenge.setPurpose(CustomerOtpChallenge.Purpose.CUSTOMER_REGISTRATION);
        challenge.setRegistrationRequestId("registration-1");
        challenge.setOtpHash(context.otpProtectionService.calculateHmac(
                "registration-1",
                "a@example.com",
                "12345678"
        ));
        PendingCustomerRegistration registration = new PendingCustomerRegistration();
        registration.setStatus(PendingCustomerRegistration.Status.PENDING);

        when(context.challengeRepository.findByIdForUpdate("registration-1"))
                .thenReturn(Optional.of(challenge));
        when(context.pendingRepository.findByIdForUpdate("registration-1"))
                .thenReturn(Optional.of(registration));

        for (int attempt = 0; attempt < 5; attempt++) {
            CustomerOtpException exception = assertThrows(
                    CustomerOtpException.class,
                    () -> context.service.verifyRegistrationOtp(
                            "registration-1",
                            "87654321"
                    )
            );
            assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
        }

        assertEquals(5, challenge.getFailedAttempts());
        assertEquals(CustomerOtpChallenge.Status.LOCKED, challenge.getStatus());
        assertTrue(challenge.getLockedUntil().isAfter(now()));
        assertEquals("a@example.com", challenge.getActiveEmail());
        assertEquals(
                PendingCustomerRegistration.Status.INVALIDATED,
                registration.getStatus()
        );
        assertThrows(
                CustomerOtpException.class,
                () -> context.service.verifyRegistrationOtp(
                        "registration-1",
                        "12345678"
                )
        );
        assertEquals(5, challenge.getFailedAttempts());
    }

    @Test
    void expiredOtpCannotVerifyAndInvalidatesPendingRegistration() {
        TestContext context = newContext();
        CustomerOtpChallenge challenge =
                pendingChallenge("registration-2", "a@example.com");
        challenge.setPurpose(CustomerOtpChallenge.Purpose.CUSTOMER_REGISTRATION);
        challenge.setRegistrationRequestId("registration-2");
        challenge.setOtpExpiresAt(now().minusSeconds(1));
        PendingCustomerRegistration registration = new PendingCustomerRegistration();
        registration.setStatus(PendingCustomerRegistration.Status.PENDING);
        when(context.challengeRepository.findByIdForUpdate("registration-2"))
                .thenReturn(Optional.of(challenge));
        when(context.pendingRepository.findByIdForUpdate("registration-2"))
                .thenReturn(Optional.of(registration));

        assertThrows(
                CustomerOtpException.class,
                () -> context.service.verifyRegistrationOtp(
                        "registration-2",
                        "12345678"
                )
        );
        assertEquals(CustomerOtpChallenge.Status.EXPIRED, challenge.getStatus());
        assertEquals(
                PendingCustomerRegistration.Status.INVALIDATED,
                registration.getStatus()
        );
    }

    @Test
    void resendCooldownIsEnforcedAndSuccessfulResendInvalidatesOldOtp() {
        TestContext context = newContext();
        CustomerOtpChallenge challenge =
                pendingChallenge("registration-3", "a@example.com");
        challenge.setPurpose(CustomerOtpChallenge.Purpose.CUSTOMER_REGISTRATION);
        challenge.setRegistrationRequestId("registration-3");
        challenge.setOtpHash(context.otpProtectionService.calculateHmac(
                "registration-3",
                "a@example.com",
                "12345678"
        ));
        challenge.setResendAvailableAt(now().plusSeconds(30));
        when(context.challengeRepository.findByIdForUpdate("registration-3"))
                .thenReturn(Optional.of(challenge));

        CustomerOtpException cooldown = assertThrows(
                CustomerOtpException.class,
                () -> context.service.resendRegistrationOtp(
                        "registration-3",
                        "127.0.0.1"
                )
        );
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, cooldown.getStatus());
        verify(context.emailService, never())
                .sendCustomerRegistrationOtp(anyString(), anyString());

        challenge.setResendAvailableAt(now().minusSeconds(1));
        when(context.rateLimitService.recordCustomerEmailOtpAndCheck(
                "a@example.com",
                "127.0.0.1"
        )).thenReturn(true);
        CustomerRegistrationOtpResponse resent =
                context.service.resendRegistrationOtp(
                        "registration-3",
                        "127.0.0.1"
                );
        org.mockito.ArgumentCaptor<String> otpCaptor =
                org.mockito.ArgumentCaptor.forClass(String.class);
        verify(context.emailService).sendCustomerRegistrationOtp(
                eq("a@example.com"),
                otpCaptor.capture()
        );

        assertEquals("registration-3", resent.registrationRequestId());
        assertEquals(CustomerOtpChallenge.Status.PENDING, challenge.getStatus());
        assertEquals(1, challenge.getResendCount());
        assertFalse(context.otpProtectionService.matches(
                challenge.getOtpHash(),
                "registration-3",
                "a@example.com",
                "12345678"
        ));
        assertTrue(context.otpProtectionService.matches(
                challenge.getOtpHash(),
                "registration-3",
                "a@example.com",
                otpCaptor.getValue()
        ));
    }

    @Test
    void completionBeforeEmailVerificationAndWeakOrMismatchedPasswordsFail() {
        TestContext context = newContext();
        CustomerOtpChallenge challenge =
                pendingChallenge("registration-4", "a@example.com");
        challenge.setPurpose(CustomerOtpChallenge.Purpose.CUSTOMER_REGISTRATION);
        challenge.setRegistrationRequestId("registration-4");
        when(context.challengeRepository.findByIdForUpdate("registration-4"))
                .thenReturn(Optional.of(challenge));

        assertThrows(
                CustomerOtpException.class,
                () -> context.service.completeRegistration(
                        "registration-4",
                        PASSWORD,
                        PASSWORD
                )
        );
        assertThrows(
                CustomerOtpException.class,
                () -> context.service.completeRegistration(
                        "registration-4",
                        "weak",
                        "weak"
                )
        );
        assertThrows(
                CustomerOtpException.class,
                () -> context.service.completeRegistration(
                        "registration-4",
                        PASSWORD,
                        "DifferentPassword@123"
                )
        );
        verify(context.passwordEncoder, never()).encode(anyString());
        verify(context.customerRepository, never())
                .saveAndFlush(any(Customer.class));
    }

    @Test
    void legacyCustomerCanSetPasswordOnlyAfterEmailOtpAndThenLogin() {
        TestContext context = newContext();
        Customer legacyCustomer = customer("legacy@example.com", null);
        ReflectionTestUtils.setField(legacyCustomer, "customerId", 7L);
        AtomicReference<CustomerOtpChallenge> challengeRef =
                new AtomicReference<>();

        when(context.rateLimitService.recordCustomerEmailOtpAndCheck(
                "legacy@example.com",
                "127.0.0.1"
        )).thenReturn(true);
        when(context.customerRepository.findByEmailIgnoreCase("legacy@example.com"))
                .thenReturn(Optional.of(legacyCustomer));
        when(context.challengeRepository.findActiveByEmailForUpdate(
                "legacy@example.com"
        )).thenReturn(Optional.empty());
        when(context.challengeRepository.saveAndFlush(
                any(CustomerOtpChallenge.class)
        )).thenAnswer(invocation -> {
            CustomerOtpChallenge challenge = invocation.getArgument(0);
            challengeRef.set(challenge);
            return challenge;
        });
        when(context.challengeRepository.findByIdForUpdate(anyString()))
                .thenAnswer(invocation ->
                        Optional.ofNullable(challengeRef.get()));
        when(context.customerRepository.findByIdForUpdate(7L))
                .thenReturn(Optional.of(legacyCustomer));
        when(context.customerRepository.saveAndFlush(legacyCustomer))
                .thenReturn(legacyCustomer);
        when(context.passwordEncoder.encode(PASSWORD)).thenReturn("bcrypt-hash");

        CustomerOtpChallengeResponse initiated =
                context.service.requestLegacyPasswordSetupOtp(
                        " Legacy@Example.com ",
                        "127.0.0.1"
                );
        org.mockito.ArgumentCaptor<String> otpCaptor =
                org.mockito.ArgumentCaptor.forClass(String.class);
        verify(context.emailService).sendCustomerPasswordSetupOtp(
                eq("legacy@example.com"),
                otpCaptor.capture()
        );
        CustomerOtpChallenge challenge = challengeRef.get();
        assertTrue(context.otpProtectionService.matches(
                challenge.getOtpHash(),
                initiated.challengeId(),
                "legacy@example.com",
                otpCaptor.getValue()
        ));
        assertThrows(
                CustomerOtpException.class,
                () -> context.service.completeLegacyPasswordSetup(
                        initiated.challengeId(),
                        PASSWORD,
                        PASSWORD
                )
        );

        context.service.verifyPasswordSetupOtp(
                initiated.challengeId(),
                otpCaptor.getValue()
        );
        context.service.completeLegacyPasswordSetup(
                initiated.challengeId(),
                PASSWORD,
                PASSWORD
        );

        assertEquals("bcrypt-hash", legacyCustomer.getPasswordHash());
        assertEquals(CustomerOtpChallenge.Status.COMPLETED, challenge.getStatus());
        verify(context.passwordEncoder, times(1)).encode(PASSWORD);
        verify(context.jwtService, never()).generateToken(any(Customer.class));

        when(context.passwordEncoder.matches(PASSWORD, "bcrypt-hash"))
                .thenReturn(true);
        when(context.jwtService.generateToken(legacyCustomer))
                .thenReturn("customer-jwt");
        when(context.jwtService.getExpiration()).thenReturn(3_600_000L);
        CustomerLoginResponse login =
                context.service.login("LEGACY@example.com", PASSWORD);
        assertEquals("customer-jwt", login.token());
        assertEquals("legacy@example.com", login.email());
        verify(context.jwtService).generateToken(legacyCustomer);
    }

    @Test
    void unknownLegacyPasswordSetupReturnsUnusableIdWithoutEmail() {
        TestContext context = newContext();
        when(context.rateLimitService.recordCustomerEmailOtpAndCheck(
                "missing@example.com",
                "127.0.0.1"
        )).thenReturn(true);
        when(context.customerRepository.findByEmailIgnoreCase(
                "missing@example.com"
        )).thenReturn(Optional.empty());

        CustomerOtpChallengeResponse response =
                context.service.requestLegacyPasswordSetupOtp(
                        "missing@example.com",
                        "127.0.0.1"
                );

        assertNotNull(response.challengeId());
        assertTrue(response.message().contains("If this customer account"));
        verify(context.challengeRepository, never())
                .saveAndFlush(any(CustomerOtpChallenge.class));
        verify(context.emailService, never())
                .sendCustomerPasswordSetupOtp(anyString(), anyString());
    }

    @Test
    void lockedLegacyPasswordSetupChallengeKeepsGenericInitiationResponse() {
        TestContext context = newContext();
        Customer legacyCustomer = customer("legacy@example.com", null);
        CustomerOtpChallenge lockedChallenge =
                pendingChallenge("previous-challenge", "legacy@example.com");
        lockedChallenge.setStatus(CustomerOtpChallenge.Status.LOCKED);
        lockedChallenge.setLockedUntil(now().plusHours(1));

        when(context.rateLimitService.recordCustomerEmailOtpAndCheck(
                "legacy@example.com",
                "127.0.0.1"
        )).thenReturn(true);
        when(context.customerRepository.findByEmailIgnoreCase("legacy@example.com"))
                .thenReturn(Optional.of(legacyCustomer));
        when(context.challengeRepository.findActiveByEmailForUpdate(
                "legacy@example.com"
        )).thenReturn(Optional.of(lockedChallenge));

        CustomerOtpChallengeResponse response =
                context.service.requestLegacyPasswordSetupOtp(
                        "legacy@example.com",
                        "127.0.0.1"
                );

        assertNotNull(response.challengeId());
        assertTrue(response.message().contains("If this customer account"));
        verify(context.emailService, never())
                .sendCustomerPasswordSetupOtp(anyString(), anyString());
    }

    @Test
    void customerLoginRejectsIncorrectPasswordWithoutIssuingJwt() {
        TestContext context = newContext();
        Customer customer = customer("a@example.com", "bcrypt-hash");
        when(context.customerRepository.findByEmailIgnoreCase("a@example.com"))
                .thenReturn(Optional.of(customer));
        when(context.passwordEncoder.matches("WrongPassword@123", "bcrypt-hash"))
                .thenReturn(false);

        assertThrows(
                BadCredentialsException.class,
                () -> context.service.login(
                        "a@example.com",
                        "WrongPassword@123"
                )
        );
        verify(context.passwordEncoder)
                .matches("WrongPassword@123", "bcrypt-hash");
        verify(context.jwtService, never()).generateToken(any(Customer.class));
    }

    private TestContext newContext() {
        CustomerRepository customerRepository = mock(CustomerRepository.class);
        PendingCustomerRegistrationRepository pendingRepository =
                mock(PendingCustomerRegistrationRepository.class);
        CustomerOtpChallengeRepository challengeRepository =
                mock(CustomerOtpChallengeRepository.class);
        CompanyRegistrationEmailService emailService =
                mock(CompanyRegistrationEmailService.class);
        CompanyRegistrationRateLimitService rateLimitService =
                mock(CompanyRegistrationRateLimitService.class);
        JwtService jwtService = mock(JwtService.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        OtpProtectionService otpProtectionService =
                new OtpProtectionService(OTP_HMAC_SECRET);
        CustomerService service = new CustomerService(
                customerRepository,
                pendingRepository,
                challengeRepository,
                emailService,
                new CustomerMobileNumberNormalizer("91"),
                rateLimitService,
                jwtService,
                otpProtectionService,
                passwordEncoder,
                transactionManager()
        );
        return new TestContext(
                service,
                customerRepository,
                pendingRepository,
                challengeRepository,
                emailService,
                rateLimitService,
                jwtService,
                passwordEncoder,
                otpProtectionService
        );
    }

    private CustomerRegisterRequest registrationRequest() {
        CustomerRegisterRequest request = new CustomerRegisterRequest();
        request.setFullName(" A Customer ");
        request.setMobileNumber("+91 98765 43210");
        request.setEmail(" A@Example.com ");
        request.setHouseNumber(" 1 ");
        request.setStreet(" Main Road ");
        request.setCity(" Hyderabad ");
        request.setState(" Telangana ");
        request.setPinCode(" 500001 ");
        request.setCountry(" India ");
        return request;
    }

    private CustomerOtpChallenge pendingChallenge(
            String challengeId,
            String email) {
        CustomerOtpChallenge challenge = new CustomerOtpChallenge();
        challenge.setChallengeId(challengeId);
        challenge.setEmail(email);
        challenge.setActiveEmail(email);
        challenge.setPurpose(CustomerOtpChallenge.Purpose.CUSTOMER_REGISTRATION);
        challenge.setRegistrationRequestId(challengeId);
        challenge.setStatus(CustomerOtpChallenge.Status.PENDING);
        challenge.setOtpExpiresAt(now().plusMinutes(4));
        challenge.setResendAvailableAt(now().plusSeconds(30));
        challenge.setCreatedAt(now());
        challenge.setUpdatedAt(now());
        return challenge;
    }

    private Customer customer(String email, String passwordHash) {
        Customer customer = new Customer();
        customer.setFullName("A Customer");
        customer.setEmail(email);
        customer.setPasswordHash(passwordHash);
        customer.setMobileNumber("9876543210");
        customer.setHouseNumber("1");
        customer.setStreet("Main Road");
        customer.setCity("Hyderabad");
        customer.setState("Telangana");
        customer.setPinCode("500001");
        customer.setCountry("India");
        return customer;
    }

    private LocalDateTime now() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }

    private PlatformTransactionManager transactionManager() {
        PlatformTransactionManager transactionManager =
                mock(PlatformTransactionManager.class);
        when(transactionManager.getTransaction(any(TransactionDefinition.class)))
                .thenReturn(new SimpleTransactionStatus());
        return transactionManager;
    }

    private record TestContext(
            CustomerService service,
            CustomerRepository customerRepository,
            PendingCustomerRegistrationRepository pendingRepository,
            CustomerOtpChallengeRepository challengeRepository,
            CompanyRegistrationEmailService emailService,
            CompanyRegistrationRateLimitService rateLimitService,
            JwtService jwtService,
            PasswordEncoder passwordEncoder,
            OtpProtectionService otpProtectionService
    ) {
    }
}
