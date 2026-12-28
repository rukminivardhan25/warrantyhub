package com.code.backend.service;

import com.code.backend.dto.CustomerLoginResponse;
import com.code.backend.dto.CustomerOtpChallengeResponse;
import com.code.backend.dto.CustomerOtpVerificationResponse;
import com.code.backend.dto.CustomerRegisterRequest;
import com.code.backend.dto.CustomerRegistrationOtpResponse;
import com.code.backend.dto.CustomerResponse;
import com.code.backend.entity.Customer;
import com.code.backend.entity.CustomerOtpChallenge;
import com.code.backend.entity.PendingCustomerRegistration;
import com.code.backend.repository.CustomerOtpChallengeRepository;
import com.code.backend.repository.CustomerRepository;
import com.code.backend.repository.PendingCustomerRegistrationRepository;
import com.code.backend.validation.CompanyPasswordPolicy;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

@Service
public class CustomerService {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(CustomerService.class);
    private static final String INVALID_OTP_MESSAGE =
            "The OTP or challenge is invalid, expired, or locked.";
    private static final String GENERIC_PASSWORD_SETUP_MESSAGE =
            "If this customer account needs a password, setup instructions will be sent.";
    private static final int OTP_EXPIRY_MINUTES = 5;
    private static final int OTP_RESEND_COOLDOWN_SECONDS = 60;
    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final int LOCK_DURATION_HOURS = 1;
    private static final int STALE_OPERATION_MINUTES = 2;

    private final CustomerRepository customerRepository;
    private final PendingCustomerRegistrationRepository pendingRegistrationRepository;
    private final CustomerOtpChallengeRepository challengeRepository;
    private final CompanyRegistrationEmailService emailService;
    private final CustomerMobileNumberNormalizer mobileNumberNormalizer;
    private final CompanyRegistrationRateLimitService rateLimitService;
    private final JwtService jwtService;
    private final OtpProtectionService otpProtectionService;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate transactionTemplate;

    public CustomerService(
            CustomerRepository customerRepository,
            PendingCustomerRegistrationRepository pendingRegistrationRepository,
            CustomerOtpChallengeRepository challengeRepository,
            CompanyRegistrationEmailService emailService,
            CustomerMobileNumberNormalizer mobileNumberNormalizer,
            CompanyRegistrationRateLimitService rateLimitService,
            JwtService jwtService,
            OtpProtectionService otpProtectionService,
            PasswordEncoder passwordEncoder,
            PlatformTransactionManager transactionManager) {
        this.customerRepository = customerRepository;
        this.pendingRegistrationRepository = pendingRegistrationRepository;
        this.challengeRepository = challengeRepository;
        this.emailService = emailService;
        this.mobileNumberNormalizer = mobileNumberNormalizer;
        this.rateLimitService = rateLimitService;
        this.jwtService = jwtService;
        this.otpProtectionService = otpProtectionService;
        this.passwordEncoder = passwordEncoder;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    public CustomerRegistrationOtpResponse requestRegistrationOtp(
            CustomerRegisterRequest request,
            String ipAddress) {
        String email = normalizeEmail(request.getEmail());
        CustomerMobileNumberNormalizer.NormalizedMobileNumber mobileNumber =
                normalizeMobileNumber(request.getMobileNumber());
        requireRateLimit(email, ipAddress);

        String registrationRequestId = UUID.randomUUID().toString();
        String otp = otpProtectionService.generateOtp();
        byte[] otpHash = otpProtectionService.calculateHmac(
                registrationRequestId,
                email,
                otp
        );

        try {
            inTransaction(() -> {
                createRegistrationChallenge(
                        request,
                        registrationRequestId,
                        email,
                        mobileNumber.nationalNumber(),
                        otpHash
                );
                return null;
            });
        } catch (DataIntegrityViolationException exception) {
            throw duplicateRegistration();
        }

        try {
            emailService.sendCustomerRegistrationOtp(email, otp);
        } catch (MailException exception) {
            markSendFailed(registrationRequestId);
            throw new CustomerOtpException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Verification email could not be sent. Please try again later."
            );
        }

        markOtpSent(registrationRequestId);
        return new CustomerRegistrationOtpResponse(
                "A verification code was sent to your email address.",
                registrationRequestId
        );
    }

    public CustomerOtpVerificationResponse verifyRegistrationOtp(
            String registrationRequestId,
            String otp) {
        VerificationClaim claim = beginVerification(
                registrationRequestId,
                CustomerOtpChallenge.Purpose.CUSTOMER_REGISTRATION
        );
        if (claim == null) {
            throw invalidChallenge();
        }

        if (!otpProtectionService.matches(
                claim.otpHash(),
                registrationRequestId,
                claim.email(),
                otp
        )) {
            recordFailedVerification(registrationRequestId);
            throw invalidChallenge();
        }

        if (!markChallengeVerified(registrationRequestId)) {
            throw invalidChallenge();
        }

        return new CustomerOtpVerificationResponse(
                "Email verified. Complete registration by setting a password."
        );
    }

    public CustomerRegistrationOtpResponse resendRegistrationOtp(
            String registrationRequestId,
            String ipAddress) {
        resendOtp(
                registrationRequestId,
                CustomerOtpChallenge.Purpose.CUSTOMER_REGISTRATION,
                ipAddress
        );
        return new CustomerRegistrationOtpResponse(
                "A new verification code was sent to your email address.",
                registrationRequestId
        );
    }

    public CustomerResponse completeRegistration(
            String registrationRequestId,
            String password,
            String confirmPassword) {
        validatePassword(password, confirmPassword);

        try {
            return inTransaction(() -> {
                CustomerOtpChallenge challenge =
                        findChallengeForUpdate(registrationRequestId);
                LocalDateTime now = now();
                if (challenge.getPurpose()
                        != CustomerOtpChallenge.Purpose.CUSTOMER_REGISTRATION
                        || challenge.getStatus()
                        != CustomerOtpChallenge.Status.VERIFIED
                        || challenge.getRegistrationRequestId() == null) {
                    throw invalidChallenge();
                }

                PendingCustomerRegistration registration =
                        pendingRegistrationRepository.findByIdForUpdate(
                                challenge.getRegistrationRequestId()
                        ).orElseThrow(this::invalidChallenge);
                if (registration.getStatus()
                        != PendingCustomerRegistration.Status.VERIFIED) {
                    throw invalidChallenge();
                }
                if (customerRepository.existsByEmailIgnoreCase(
                        registration.getEmail())
                        || customerRepository.existsByMobileNumber(
                        registration.getMobileNumber())) {
                    throw duplicateRegistration();
                }

                Customer customer = new Customer();
                customer.setFullName(registration.getFullName());
                customer.setEmail(registration.getEmail());
                customer.setMobileNumber(registration.getMobileNumber());
                customer.setPasswordHash(passwordEncoder.encode(password));
                customer.setHouseNumber(registration.getHouseNumber());
                customer.setStreet(registration.getStreet());
                customer.setCity(registration.getCity());
                customer.setState(registration.getState());
                customer.setPinCode(registration.getPinCode());
                customer.setCountry(registration.getCountry());
                Customer savedCustomer = customerRepository.saveAndFlush(customer);

                challenge.setStatus(CustomerOtpChallenge.Status.COMPLETED);
                challenge.setCompletedAt(now);
                challenge.setActiveEmail(null);
                challenge.setUpdatedAt(now);
                registration.setStatus(
                        PendingCustomerRegistration.Status.COMPLETED
                );
                registration.setCompletedAt(now);
                registration.setActiveEmail(null);
                registration.setActiveMobileNumber(null);

                return toCustomerResponse(
                        savedCustomer,
                        "Customer registered successfully."
                );
            });
        } catch (DataIntegrityViolationException exception) {
            throw duplicateRegistration();
        }
    }

    public CustomerLoginResponse login(String rawEmail, String password) {
        String email = normalizeEmail(rawEmail);
        Customer customer = customerRepository.findByEmailIgnoreCase(email)
                .orElseThrow(this::invalidCredentials);
        String passwordHash = customer.getPasswordHash();
        if (passwordHash == null
                || !passwordEncoder.matches(password, passwordHash)) {
            throw invalidCredentials();
        }

        return new CustomerLoginResponse(
                jwtService.generateToken(customer),
                "Bearer",
                jwtService.getExpiration() / 1000,
                customer.getCustomerId(),
                customer.getFullName(),
                customer.getMobileNumber(),
                customer.getEmail()
        );
    }

    public CustomerOtpChallengeResponse requestLegacyPasswordSetupOtp(
            String rawEmail,
            String ipAddress) {
        String email = normalizeEmail(rawEmail);
        requireRateLimit(email, ipAddress);
        String challengeId = UUID.randomUUID().toString();
        String otp = otpProtectionService.generateOtp();
        byte[] otpHash = otpProtectionService.calculateHmac(
                challengeId,
                email,
                otp
        );

        CustomerOtpChallenge challenge;
        try {
            challenge = inTransaction(() ->
                    createLegacyPasswordSetupChallenge(
                            challengeId,
                            email,
                            otpHash
                    )
            );
        } catch (DataIntegrityViolationException | CustomerOtpException exception) {
            return genericPasswordSetupResponse(challengeId);
        }

        if (challenge == null) {
            return genericPasswordSetupResponse(challengeId);
        }

        try {
            emailService.sendCustomerPasswordSetupOtp(email, otp);
        } catch (MailException exception) {
            markSendFailed(challengeId);
            LOGGER.error(
                    "Customer password setup email delivery failed ({})",
                    exception.getClass().getSimpleName()
            );
            return genericPasswordSetupResponse(challengeId);
        }

        markOtpSent(challengeId);
        return genericPasswordSetupResponse(challengeId);
    }

    public CustomerOtpVerificationResponse verifyPasswordSetupOtp(
            String challengeId,
            String otp) {
        VerificationClaim claim = beginVerification(
                challengeId,
                CustomerOtpChallenge.Purpose.CUSTOMER_PASSWORD_SETUP
        );
        if (claim == null) {
            throw invalidChallenge();
        }

        if (!otpProtectionService.matches(
                claim.otpHash(),
                challengeId,
                claim.email(),
                otp
        )) {
            recordFailedVerification(challengeId);
            throw invalidChallenge();
        }

        if (!markChallengeVerified(challengeId)) {
            throw invalidChallenge();
        }
        return new CustomerOtpVerificationResponse(
                "Email verified. Complete password setup."
        );
    }

    public CustomerOtpChallengeResponse resendPasswordSetupOtp(
            String challengeId,
            String ipAddress) {
        resendOtp(
                challengeId,
                CustomerOtpChallenge.Purpose.CUSTOMER_PASSWORD_SETUP,
                ipAddress
        );
        return genericPasswordSetupResponse(challengeId);
    }

    public CustomerOtpVerificationResponse completeLegacyPasswordSetup(
            String challengeId,
            String password,
            String confirmPassword) {
        validatePassword(password, confirmPassword);
        inTransaction(() -> {
            CustomerOtpChallenge challenge = findChallengeForUpdate(challengeId);
            if (challenge.getPurpose()
                    != CustomerOtpChallenge.Purpose.CUSTOMER_PASSWORD_SETUP
                    || challenge.getStatus()
                    != CustomerOtpChallenge.Status.VERIFIED
                    || challenge.getCustomerId() == null) {
                throw invalidChallenge();
            }

            Customer customer = customerRepository.findByIdForUpdate(
                    challenge.getCustomerId()
            ).orElseThrow(this::invalidChallenge);
            if (customer.getPasswordHash() != null
                    || !customer.getEmail().equalsIgnoreCase(
                    challenge.getEmail())) {
                throw invalidChallenge();
            }

            customer.setPasswordHash(passwordEncoder.encode(password));
            customer.setUpdatedAt(now());
            customerRepository.saveAndFlush(customer);
            challenge.setStatus(CustomerOtpChallenge.Status.COMPLETED);
            challenge.setCompletedAt(now());
            challenge.setActiveEmail(null);
            challenge.setUpdatedAt(now());
            return null;
        });

        return new CustomerOtpVerificationResponse(
                "Password set successfully. Sign in with your email and password."
        );
    }

    private void createRegistrationChallenge(
            CustomerRegisterRequest request,
            String registrationRequestId,
            String email,
            String mobileNumber,
            byte[] otpHash) {
        if (customerRepository.existsByEmailIgnoreCase(email)
                || customerRepository.existsByMobileNumber(mobileNumber)) {
            throw duplicateRegistration();
        }

        invalidatePreviousActiveChallenge(email, now());

        PendingCustomerRegistration registration =
                new PendingCustomerRegistration();
        registration.setRegistrationRequestId(registrationRequestId);
        registration.setFullName(trim(request.getFullName()));
        registration.setMobileNumber(mobileNumber);
        registration.setEmail(email);
        registration.setActiveEmail(email);
        registration.setActiveMobileNumber(mobileNumber);
        registration.setHouseNumber(trim(request.getHouseNumber()));
        registration.setStreet(trim(request.getStreet()));
        registration.setCity(trim(request.getCity()));
        registration.setState(trim(request.getState()));
        registration.setPinCode(trim(request.getPinCode()));
        registration.setCountry(trim(request.getCountry()));
        registration.setStatus(PendingCustomerRegistration.Status.PENDING);
        registration.setCreatedAt(now());
        pendingRegistrationRepository.saveAndFlush(registration);

        CustomerOtpChallenge challenge = newChallenge(
                registrationRequestId,
                email,
                CustomerOtpChallenge.Purpose.CUSTOMER_REGISTRATION,
                registrationRequestId,
                null,
                otpHash
        );
        challengeRepository.saveAndFlush(challenge);
    }

    private CustomerOtpChallenge createLegacyPasswordSetupChallenge(
            String challengeId,
            String email,
            byte[] otpHash) {
        Customer customer = customerRepository.findByEmailIgnoreCase(email)
                .orElse(null);
        if (customer == null || customer.getPasswordHash() != null) {
            return null;
        }

        invalidatePreviousActiveChallenge(email, now());
        CustomerOtpChallenge challenge = newChallenge(
                challengeId,
                email,
                CustomerOtpChallenge.Purpose.CUSTOMER_PASSWORD_SETUP,
                null,
                customer.getCustomerId(),
                otpHash
        );
        return challengeRepository.saveAndFlush(challenge);
    }

    private CustomerOtpChallenge newChallenge(
            String challengeId,
            String email,
            CustomerOtpChallenge.Purpose purpose,
            String registrationRequestId,
            Long customerId,
            byte[] otpHash) {
        LocalDateTime now = now();
        CustomerOtpChallenge challenge = new CustomerOtpChallenge();
        challenge.setChallengeId(challengeId);
        challenge.setEmail(email);
        challenge.setActiveEmail(email);
        challenge.setPurpose(purpose);
        challenge.setRegistrationRequestId(registrationRequestId);
        challenge.setCustomerId(customerId);
        challenge.setOtpHash(otpHash);
        challenge.setStatus(CustomerOtpChallenge.Status.REQUESTING);
        challenge.setFailedAttempts(0);
        challenge.setResendCount(0);
        challenge.setCreatedAt(now);
        challenge.setUpdatedAt(now);
        return challenge;
    }

    private void invalidatePreviousActiveChallenge(
            String email,
            LocalDateTime now) {
        Optional<CustomerOtpChallenge> previous =
                challengeRepository.findActiveByEmailForUpdate(email);
        if (previous.isEmpty()) {
            return;
        }

        CustomerOtpChallenge challenge = previous.get();
        if (challenge.getStatus() == CustomerOtpChallenge.Status.LOCKED
                && challenge.getLockedUntil() != null
                && challenge.getLockedUntil().isAfter(now)) {
            throw new CustomerOtpException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "This email verification challenge is temporarily locked."
            );
        }
        boolean operationInProgress =
                challenge.getStatus() == CustomerOtpChallenge.Status.REQUESTING
                        || challenge.getStatus()
                        == CustomerOtpChallenge.Status.VERIFYING
                        || challenge.getStatus()
                        == CustomerOtpChallenge.Status.RESENDING;
        boolean staleOperation = operationInProgress
                && challenge.getUpdatedAt() != null
                && challenge.getUpdatedAt().isBefore(
                now.minusMinutes(STALE_OPERATION_MINUTES)
        );
        if (operationInProgress && !staleOperation) {
            throw new CustomerOtpException(
                    HttpStatus.CONFLICT,
                    "An email verification request is already in progress."
            );
        }

        challenge.setStatus(CustomerOtpChallenge.Status.INVALIDATED);
        challenge.setActiveEmail(null);
        challenge.setOtpHash(null);
        challenge.setUpdatedAt(now);
        invalidatePendingRegistration(challenge);
    }

    private VerificationClaim beginVerification(
            String challengeId,
            CustomerOtpChallenge.Purpose purpose) {
        return inTransaction(() -> {
            Optional<CustomerOtpChallenge> optional =
                    challengeRepository.findByIdForUpdate(challengeId);
            if (optional.isEmpty()) {
                return null;
            }

            CustomerOtpChallenge challenge = optional.get();
            LocalDateTime now = now();
            if (challenge.getPurpose() != purpose
                    || challenge.getStatus()
                    != CustomerOtpChallenge.Status.PENDING
                    || (challenge.getLockedUntil() != null
                    && challenge.getLockedUntil().isAfter(now))) {
                return null;
            }
            if (challenge.getOtpExpiresAt() == null
                    || !challenge.getOtpExpiresAt().isAfter(now)) {
                expireChallenge(challenge, now);
                invalidatePendingRegistration(challenge);
                return null;
            }

            challenge.setStatus(CustomerOtpChallenge.Status.VERIFYING);
            challenge.setUpdatedAt(now);
            byte[] otpHash = challenge.getOtpHash();
            return new VerificationClaim(
                    challenge.getEmail(),
                    otpHash == null ? null : otpHash.clone()
            );
        });
    }

    private boolean markChallengeVerified(String challengeId) {
        return inTransaction(() -> {
            CustomerOtpChallenge challenge = findChallengeForUpdate(challengeId);
            LocalDateTime now = now();
            if (challenge.getStatus() != CustomerOtpChallenge.Status.VERIFYING
                    || challenge.getOtpExpiresAt() == null
                    || !challenge.getOtpExpiresAt().isAfter(now)) {
                expireChallenge(challenge, now);
                invalidatePendingRegistration(challenge);
                return false;
            }

            if (challenge.getPurpose()
                    == CustomerOtpChallenge.Purpose.CUSTOMER_REGISTRATION) {
                PendingCustomerRegistration registration =
                        pendingRegistrationRepository.findByIdForUpdate(
                                challenge.getRegistrationRequestId()
                        ).orElse(null);
                if (registration == null
                        || registration.getStatus()
                        != PendingCustomerRegistration.Status.PENDING) {
                    invalidateChallenge(challenge, now);
                    return false;
                }
                registration.setStatus(
                        PendingCustomerRegistration.Status.VERIFIED
                );
            } else if (challenge.getPurpose()
                    == CustomerOtpChallenge.Purpose.CUSTOMER_PASSWORD_SETUP) {
                Customer customer = challenge.getCustomerId() == null
                        ? null
                        : customerRepository.findByIdForUpdate(
                        challenge.getCustomerId()
                ).orElse(null);
                if (customer == null || customer.getPasswordHash() != null) {
                    invalidateChallenge(challenge, now);
                    return false;
                }
            } else {
                invalidateChallenge(challenge, now);
                return false;
            }

            challenge.setStatus(CustomerOtpChallenge.Status.VERIFIED);
            challenge.setVerifiedAt(now);
            challenge.setOtpHash(null);
            challenge.setOtpExpiresAt(null);
            challenge.setResendAvailableAt(null);
            challenge.setUpdatedAt(now);
            return true;
        });
    }

    private void recordFailedVerification(String challengeId) {
        inTransaction(() -> {
            challengeRepository.findByIdForUpdate(challengeId)
                    .ifPresent(challenge -> {
                        if (challenge.getStatus()
                                != CustomerOtpChallenge.Status.VERIFYING) {
                            return;
                        }
                        LocalDateTime now = now();
                        int attempts = challenge.getFailedAttempts() + 1;
                        challenge.setFailedAttempts(attempts);
                        if (attempts >= MAX_FAILED_ATTEMPTS) {
                            challenge.setStatus(CustomerOtpChallenge.Status.LOCKED);
                            challenge.setLockedUntil(
                                    now.plusHours(LOCK_DURATION_HOURS)
                            );
                            invalidatePendingRegistration(challenge);
                        } else {
                            challenge.setStatus(CustomerOtpChallenge.Status.PENDING);
                        }
                        challenge.setUpdatedAt(now);
                    });
            return null;
        });
    }

    private void resendOtp(
            String challengeId,
            CustomerOtpChallenge.Purpose purpose,
            String ipAddress) {
        ResendResult result = beginResend(challengeId, purpose);
        if (result.claim() == null) {
            throw resendFailure(result.failure());
        }
        ResendClaim claim = result.claim();
        if (!rateLimitService.recordCustomerEmailOtpAndCheck(
                claim.email(),
                safeIpAddress(ipAddress))) {
            releaseResend(challengeId);
            throw new CustomerOtpException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "OTP resend limit reached. Try again later."
            );
        }

        String otp = otpProtectionService.generateOtp();
        byte[] otpHash = otpProtectionService.calculateHmac(
                challengeId,
                claim.email(),
                otp
        );
        replaceOtpHashBeforeResend(challengeId, otpHash);
        try {
            if (purpose
                    == CustomerOtpChallenge.Purpose.CUSTOMER_REGISTRATION) {
                emailService.sendCustomerRegistrationOtp(claim.email(), otp);
            } else {
                emailService.sendCustomerPasswordSetupOtp(claim.email(), otp);
            }
            finishResendSuccessfully(challengeId);
        } catch (MailException exception) {
            markSendFailed(challengeId);
            throw new CustomerOtpException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Verification email could not be sent. Please try again later."
            );
        }
    }

    private ResendResult beginResend(
            String challengeId,
            CustomerOtpChallenge.Purpose purpose) {
        return inTransaction(() -> {
            Optional<CustomerOtpChallenge> optional =
                    challengeRepository.findByIdForUpdate(challengeId);
            if (optional.isEmpty()) {
                return new ResendResult(null, ResendFailure.NOT_AVAILABLE);
            }
            CustomerOtpChallenge challenge = optional.get();
            LocalDateTime now = now();
            if (challenge.getPurpose() != purpose
                    || challenge.getStatus()
                    != CustomerOtpChallenge.Status.PENDING
                    || (challenge.getLockedUntil() != null
                    && challenge.getLockedUntil().isAfter(now))) {
                return new ResendResult(null, ResendFailure.NOT_AVAILABLE);
            }
            if (challenge.getOtpExpiresAt() == null
                    || !challenge.getOtpExpiresAt().isAfter(now)) {
                expireChallenge(challenge, now);
                invalidatePendingRegistration(challenge);
                return new ResendResult(null, ResendFailure.NOT_AVAILABLE);
            }
            if (challenge.getResendAvailableAt() == null
                    || challenge.getResendAvailableAt().isAfter(now)) {
                return new ResendResult(null, ResendFailure.COOLDOWN);
            }

            challenge.setStatus(CustomerOtpChallenge.Status.RESENDING);
            challenge.setUpdatedAt(now);
            return new ResendResult(
                    new ResendClaim(challenge.getEmail()),
                    null
            );
        });
    }

    private void replaceOtpHashBeforeResend(
            String challengeId,
            byte[] otpHash) {
        inTransaction(() -> {
            CustomerOtpChallenge challenge = findChallengeForUpdate(challengeId);
            if (challenge.getStatus()
                    != CustomerOtpChallenge.Status.RESENDING) {
                throw invalidChallenge();
            }
            challenge.setOtpHash(otpHash);
            challenge.setUpdatedAt(now());
            return null;
        });
    }

    private void finishResendSuccessfully(String challengeId) {
        inTransaction(() -> {
            challengeRepository.findByIdForUpdate(challengeId)
                    .ifPresent(challenge -> {
                        if (challenge.getStatus()
                                != CustomerOtpChallenge.Status.RESENDING) {
                            return;
                        }
                        LocalDateTime now = now();
                        challenge.setResendCount(
                                challenge.getResendCount() + 1
                        );
                        challenge.setOtpExpiresAt(
                                now.plusMinutes(OTP_EXPIRY_MINUTES)
                        );
                        challenge.setResendAvailableAt(
                                now.plusSeconds(OTP_RESEND_COOLDOWN_SECONDS)
                        );
                        challenge.setStatus(CustomerOtpChallenge.Status.PENDING);
                        challenge.setUpdatedAt(now);
                    });
            return null;
        });
    }

    private void releaseResend(String challengeId) {
        inTransaction(() -> {
            challengeRepository.findByIdForUpdate(challengeId)
                    .ifPresent(challenge -> {
                        if (challenge.getStatus()
                                == CustomerOtpChallenge.Status.RESENDING) {
                            challenge.setStatus(CustomerOtpChallenge.Status.PENDING);
                            challenge.setUpdatedAt(now());
                        }
                    });
            return null;
        });
    }

    private void markOtpSent(String challengeId) {
        inTransaction(() -> {
            CustomerOtpChallenge challenge = findChallengeForUpdate(challengeId);
            if (challenge.getStatus()
                    != CustomerOtpChallenge.Status.REQUESTING) {
                throw invalidChallenge();
            }

            LocalDateTime now = now();
            challenge.setOtpExpiresAt(now.plusMinutes(OTP_EXPIRY_MINUTES));
            challenge.setResendAvailableAt(
                    now.plusSeconds(OTP_RESEND_COOLDOWN_SECONDS)
            );
            challenge.setStatus(CustomerOtpChallenge.Status.PENDING);
            challenge.setUpdatedAt(now);
            return null;
        });
    }

    private void markSendFailed(String challengeId) {
        inTransaction(() -> {
            challengeRepository.findByIdForUpdate(challengeId)
                    .ifPresent(challenge -> {
                        challenge.setStatus(CustomerOtpChallenge.Status.FAILED);
                        challenge.setActiveEmail(null);
                        challenge.setOtpHash(null);
                        challenge.setUpdatedAt(now());
                        invalidatePendingRegistration(challenge);
                    });
            return null;
        });
    }

    private void invalidatePendingRegistration(
            CustomerOtpChallenge challenge) {
        if (challenge.getRegistrationRequestId() == null) {
            return;
        }
        pendingRegistrationRepository.findByIdForUpdate(
                challenge.getRegistrationRequestId()
        ).ifPresent(registration -> {
            registration.setStatus(
                    PendingCustomerRegistration.Status.INVALIDATED
            );
            registration.setActiveEmail(null);
            registration.setActiveMobileNumber(null);
        });
    }

    private void expireChallenge(
            CustomerOtpChallenge challenge,
            LocalDateTime now) {
        challenge.setStatus(CustomerOtpChallenge.Status.EXPIRED);
        challenge.setActiveEmail(null);
        challenge.setOtpHash(null);
        challenge.setUpdatedAt(now);
    }

    private void invalidateChallenge(
            CustomerOtpChallenge challenge,
            LocalDateTime now) {
        challenge.setStatus(CustomerOtpChallenge.Status.INVALIDATED);
        challenge.setActiveEmail(null);
        challenge.setOtpHash(null);
        challenge.setUpdatedAt(now);
        invalidatePendingRegistration(challenge);
    }

    private CustomerOtpChallenge findChallengeForUpdate(String challengeId) {
        return challengeRepository.findByIdForUpdate(challengeId)
                .orElseThrow(this::invalidChallenge);
    }

    private CustomerOtpChallengeResponse genericPasswordSetupResponse(
            String challengeId) {
        return new CustomerOtpChallengeResponse(
                GENERIC_PASSWORD_SETUP_MESSAGE,
                challengeId
        );
    }

    private CustomerResponse toCustomerResponse(
            Customer customer,
            String message) {
        CustomerResponse response = new CustomerResponse();
        response.setCustomerId(customer.getCustomerId());
        response.setFullName(customer.getFullName());
        response.setMobileNumber(customer.getMobileNumber());
        response.setEmail(customer.getEmail());
        response.setHouseNumber(customer.getHouseNumber());
        response.setStreet(customer.getStreet());
        response.setCity(customer.getCity());
        response.setState(customer.getState());
        response.setPinCode(customer.getPinCode());
        response.setCountry(customer.getCountry());
        response.setCreatedAt(customer.getCreatedAt());
        response.setMessage(message);
        return response;
    }

    private void validatePassword(String password, String confirmation) {
        try {
            CompanyPasswordPolicy.validate(password, confirmation);
        } catch (CompanyRegistrationException exception) {
            throw new CustomerOtpException(
                    exception.getStatus(),
                    exception.getMessage()
            );
        }
    }

    private void requireRateLimit(String email, String ipAddress) {
        if (!rateLimitService.recordCustomerEmailOtpAndCheck(
                email,
                safeIpAddress(ipAddress))) {
            throw new CustomerOtpException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Customer verification request limit reached. Try again later."
            );
        }
    }

    private CustomerMobileNumberNormalizer.NormalizedMobileNumber
    normalizeMobileNumber(String input) {
        try {
            return mobileNumberNormalizer.normalize(input);
        } catch (IllegalArgumentException exception) {
            throw new CustomerOtpException(
                    HttpStatus.BAD_REQUEST,
                    exception.getMessage()
            );
        } catch (IllegalStateException exception) {
            throw new CustomerOtpException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    exception.getMessage()
            );
        }
    }

    private String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new CustomerOtpException(
                    HttpStatus.BAD_REQUEST,
                    "A valid email address is required."
            );
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String trim(String value) {
        return value.trim();
    }

    private String safeIpAddress(String ipAddress) {
        return ipAddress == null || ipAddress.isBlank()
                ? "unknown"
                : ipAddress;
    }

    private CustomerOtpException duplicateRegistration() {
        return new CustomerOtpException(
                HttpStatus.CONFLICT,
                "This email address or mobile number is already registered."
        );
    }

    private CustomerOtpException invalidChallenge() {
        return new CustomerOtpException(
                HttpStatus.BAD_REQUEST,
                INVALID_OTP_MESSAGE
        );
    }

    private BadCredentialsException invalidCredentials() {
        return new BadCredentialsException("Invalid email or password.");
    }

    private CustomerOtpException resendFailure(ResendFailure failure) {
        if (failure == ResendFailure.COOLDOWN) {
            return new CustomerOtpException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Wait for the resend cooldown before requesting another OTP."
            );
        }
        return invalidChallenge();
    }

    private <T> T inTransaction(Supplier<T> operation) {
        return transactionTemplate.execute(status -> operation.get());
    }

    private LocalDateTime now() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }

    private enum ResendFailure {
        NOT_AVAILABLE,
        COOLDOWN
    }

    private record VerificationClaim(
            String email,
            byte[] otpHash
    ) {
    }

    private record ResendClaim(String email) {
    }

    private record ResendResult(
            ResendClaim claim,
            ResendFailure failure
    ) {
    }
}
