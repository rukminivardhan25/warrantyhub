

package com.code.backend.controller;

import com.code.backend.dto.CompanyLoginRequest;
import com.code.backend.dto.CompanyRegistrationRequest;
import com.code.backend.dto.CompanyRegistrationChallengeResponse;
import com.code.backend.dto.CompanyRegistrationErrorResponse;
import com.code.backend.dto.CompanyRegistrationOtpResponse;
import com.code.backend.dto.CompanyResponse;
import com.code.backend.dto.CompleteCompanyRegistrationRequest;
import com.code.backend.dto.ForgotCompanyPasswordRequest;
import com.code.backend.dto.LoginResponse;
import com.code.backend.dto.PasswordResetOtpResponse;
import com.code.backend.dto.PasswordResetRequestResponse;
import com.code.backend.dto.PasswordResetResponse;
import com.code.backend.dto.ResendCompanyRegistrationOtpRequest;
import com.code.backend.dto.ResendPasswordResetOtpRequest;
import com.code.backend.dto.ResetCompanyPasswordRequest;
import com.code.backend.dto.VerifyCompanyRegistrationOtpRequest;
import com.code.backend.dto.VerifyPasswordResetOtpRequest;
import com.code.backend.service.CompanyRegistrationException;
import com.code.backend.service.CompanyRegistrationService;
import com.code.backend.service.CompanyPasswordResetService;
import com.code.backend.service.CompanyService;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.*;

import java.util.Objects;

@RestController
@RequestMapping("/api/companies")
public class CompanyController {

    private final CompanyService companyService;
    private final CompanyRegistrationService registrationService;
    private final CompanyPasswordResetService passwordResetService;

    public CompanyController(
            CompanyService companyService,
            CompanyRegistrationService registrationService,
            CompanyPasswordResetService passwordResetService) {
        this.companyService = companyService;
        this.registrationService = registrationService;
        this.passwordResetService = passwordResetService;
    }

    @PostMapping("/register")
    public ResponseEntity<CompanyRegistrationChallengeResponse> initiateRegistration(
            @Valid @RequestBody CompanyRegistrationRequest request,
            @RequestHeader(value = "X-Client-Id", required = false)
            String clientId,
            HttpServletRequest servletRequest) {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(registrationService.initiate(
                        request.getCompanyName(),
                        request.getEmail(),
                        request.getContactNumber(),
                        clientId,
                        servletRequest.getRemoteAddr()
                ));
    }

    @PostMapping("/register/verify-otp")
    public ResponseEntity<CompanyRegistrationOtpResponse> verifyRegistrationOtp(
            @Valid @RequestBody VerifyCompanyRegistrationOtpRequest request,
            @RequestHeader(value = "X-Client-Id", required = false)
            String clientId) {
        CompanyRegistrationOtpResponse response =
                registrationService.verifyOtp(
                        request.registrationId(),
                        request.otp(),
                        clientId
                );
        if (response.verified()) {
            return ResponseEntity.ok(response);
        }
        return ResponseEntity.status(
                response.locked()
                        ? HttpStatus.LOCKED
                        : HttpStatus.BAD_REQUEST
        ).body(response);
    }

    @PostMapping("/register/resend-otp")
    public ResponseEntity<CompanyRegistrationChallengeResponse> resendRegistrationOtp(
            @Valid @RequestBody ResendCompanyRegistrationOtpRequest request,
            @RequestHeader(value = "X-Client-Id", required = false)
            String clientId,
            HttpServletRequest servletRequest) {
        return ResponseEntity.ok(registrationService.resendOtp(
                request.registrationId(),
                clientId,
                servletRequest.getRemoteAddr()
        ));
    }

    @PostMapping("/register/complete")
    public ResponseEntity<CompanyResponse> completeRegistration(
            @Valid @RequestBody CompleteCompanyRegistrationRequest request,
            @RequestHeader(value = "X-Client-Id", required = false)
            String clientId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(registrationService.complete(
                        request.registrationId(),
                        request.password(),
                        request.confirmPassword(),
                        clientId
                ));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<PasswordResetRequestResponse> requestPasswordReset(
            @Valid @RequestBody ForgotCompanyPasswordRequest request,
            HttpServletRequest servletRequest) {
        return ResponseEntity.accepted()
                .body(passwordResetService.requestReset(
                        request.getEmail(),
                        servletRequest.getRemoteAddr()
                ));
    }

    @PostMapping("/forgot-password/verify-otp")
    public ResponseEntity<PasswordResetOtpResponse> verifyPasswordResetOtp(
            @Valid @RequestBody VerifyPasswordResetOtpRequest request) {
        PasswordResetOtpResponse response =
                passwordResetService.verifyOtp(
                        request.resetRequestId(),
                        request.otp()
                );
        if (response.verified()) {
            return ResponseEntity.ok(response);
        }
        return ResponseEntity.badRequest().body(response);
    }

    @PostMapping("/forgot-password/resend-otp")
    public ResponseEntity<PasswordResetRequestResponse> resendPasswordResetOtp(
            @Valid @RequestBody ResendPasswordResetOtpRequest request,
            HttpServletRequest servletRequest) {
        return ResponseEntity.accepted()
                .body(passwordResetService.resendOtp(
                        request.resetRequestId(),
                        servletRequest.getRemoteAddr()
                ));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<PasswordResetResponse> resetPassword(
            @Valid @RequestBody ResetCompanyPasswordRequest request) {
        return ResponseEntity.ok(passwordResetService.resetPassword(
                request.resetToken(),
                request.newPassword(),
                request.confirmPassword()
        ));
    }

    // Company Login
    @PostMapping("/login")
    public ResponseEntity<?> loginCompany(
            @Valid @RequestBody CompanyLoginRequest request) {

        try {
            LoginResponse response =
                    companyService.loginCompany(
                            request.getEmail(),
                            request.getPassword()
                    );

            return ResponseEntity.ok(response);

        } catch (BadCredentialsException exception) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body("Invalid email or password");
        }
    }

    @ExceptionHandler(CompanyRegistrationException.class)
    public ResponseEntity<CompanyRegistrationErrorResponse> handleRegistrationError(
            CompanyRegistrationException exception) {
        return ResponseEntity.status(exception.getStatus())
                .body(new CompanyRegistrationErrorResponse(
                        exception.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<CompanyRegistrationErrorResponse> handleValidationError(
            MethodArgumentNotValidException exception) {
        FieldError fieldError = exception.getBindingResult()
                .getFieldErrors()
                .stream()
                .findFirst()
                .orElse(null);
        String message = fieldError == null
                ? "Request validation failed."
                : Objects.requireNonNullElse(
                        fieldError.getDefaultMessage(),
                        "Request validation failed.");
        return ResponseEntity.badRequest()
                .body(new CompanyRegistrationErrorResponse(message));
    }

    @ExceptionHandler({
            MissingRequestHeaderException.class,
            HttpMessageNotReadableException.class
    })
    public ResponseEntity<CompanyRegistrationErrorResponse> handleMalformedRequest(
            Exception exception) {
        return ResponseEntity.badRequest()
                .body(new CompanyRegistrationErrorResponse(
                        "Request is missing a required header or contains invalid JSON."));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<CompanyRegistrationErrorResponse> handleDuplicateCompany(
            DataIntegrityViolationException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new CompanyRegistrationErrorResponse(
                        "Company registration conflicts with an existing record."));
    }
}
