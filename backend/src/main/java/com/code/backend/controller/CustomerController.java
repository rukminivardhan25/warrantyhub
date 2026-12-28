package com.code.backend.controller;

import com.code.backend.dto.CompleteCustomerRegistrationRequest;
import com.code.backend.dto.CustomerLoginRequest;
import com.code.backend.dto.CustomerLoginResponse;
import com.code.backend.dto.CustomerOtpChallengeResponse;
import com.code.backend.dto.CustomerOtpErrorResponse;
import com.code.backend.dto.CustomerOtpResendRequest;
import com.code.backend.dto.CustomerOtpVerificationRequest;
import com.code.backend.dto.CustomerOtpVerificationResponse;
import com.code.backend.dto.CustomerPasswordSetupCompleteRequest;
import com.code.backend.dto.CustomerPasswordSetupOtpRequest;
import com.code.backend.dto.CustomerRegisterRequest;
import com.code.backend.dto.CustomerRegistrationOtpResponse;
import com.code.backend.dto.CustomerRegistrationResendRequest;
import com.code.backend.dto.CustomerRegistrationVerificationRequest;
import com.code.backend.dto.CustomerResponse;
import com.code.backend.service.CustomerOtpException;
import com.code.backend.service.CustomerService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/customer")
public class CustomerController {

    private final CustomerService customerService;

    public CustomerController(CustomerService customerService) {
        this.customerService = customerService;
    }

    @PostMapping("/register/request-otp")
    public ResponseEntity<CustomerRegistrationOtpResponse> requestRegistrationOtp(
            @Valid @RequestBody CustomerRegisterRequest request,
            HttpServletRequest servletRequest) {
        return ResponseEntity.accepted().body(
                customerService.requestRegistrationOtp(
                        request,
                        servletRequest.getRemoteAddr()
                )
        );
    }

    @PostMapping("/register/verify-otp")
    public ResponseEntity<CustomerOtpVerificationResponse>
    verifyRegistrationOtp(
            @Valid @RequestBody CustomerRegistrationVerificationRequest request) {
        return ResponseEntity.ok(
                customerService.verifyRegistrationOtp(
                        request.registrationRequestId(),
                        request.otp()
                )
        );
    }

    @PostMapping("/register/resend-otp")
    public ResponseEntity<CustomerRegistrationOtpResponse> resendRegistrationOtp(
            @Valid @RequestBody CustomerRegistrationResendRequest request,
            HttpServletRequest servletRequest) {
        return ResponseEntity.ok(
                customerService.resendRegistrationOtp(
                        request.registrationRequestId(),
                        servletRequest.getRemoteAddr()
                )
        );
    }

    @PostMapping("/register/complete")
    public ResponseEntity<CustomerResponse> completeRegistration(
            @Valid @RequestBody CompleteCustomerRegistrationRequest request) {
        return ResponseEntity.ok(customerService.completeRegistration(
                request.registrationRequestId(),
                request.password(),
                request.confirmPassword()
        ));
    }

    @PostMapping("/login")
    public ResponseEntity<CustomerLoginResponse> login(
            @Valid @RequestBody CustomerLoginRequest request) {
        return ResponseEntity.ok(customerService.login(
                request.getEmail(),
                request.getPassword()
        ));
    }

    @PostMapping("/password/setup/request-otp")
    public ResponseEntity<CustomerOtpChallengeResponse> requestPasswordSetupOtp(
            @Valid @RequestBody CustomerPasswordSetupOtpRequest request,
            HttpServletRequest servletRequest) {
        return ResponseEntity.accepted().body(
                customerService.requestLegacyPasswordSetupOtp(
                        request.email(),
                        servletRequest.getRemoteAddr()
                )
        );
    }

    @PostMapping("/password/setup/verify-otp")
    public ResponseEntity<CustomerOtpVerificationResponse>
    verifyPasswordSetupOtp(
            @Valid @RequestBody CustomerOtpVerificationRequest request) {
        return ResponseEntity.ok(customerService.verifyPasswordSetupOtp(
                request.challengeId(),
                request.otp()
        ));
    }

    @PostMapping("/password/setup/resend-otp")
    public ResponseEntity<CustomerOtpChallengeResponse> resendPasswordSetupOtp(
            @Valid @RequestBody CustomerOtpResendRequest request,
            HttpServletRequest servletRequest) {
        return ResponseEntity.accepted().body(
                customerService.resendPasswordSetupOtp(
                        request.challengeId(),
                        servletRequest.getRemoteAddr()
                )
        );
    }

    @PostMapping("/password/setup/complete")
    public ResponseEntity<CustomerOtpVerificationResponse>
    completePasswordSetup(
            @Valid @RequestBody CustomerPasswordSetupCompleteRequest request) {
        return ResponseEntity.ok(
                customerService.completeLegacyPasswordSetup(
                        request.challengeId(),
                        request.password(),
                        request.confirmPassword()
                )
        );
    }

    @ExceptionHandler(CustomerOtpException.class)
    public ResponseEntity<CustomerOtpErrorResponse> handleOtpException(
            CustomerOtpException exception) {
        return ResponseEntity.status(exception.getStatus())
                .body(new CustomerOtpErrorResponse(exception.getMessage()));
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<CustomerOtpErrorResponse> handleBadCredentials() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(new CustomerOtpErrorResponse(
                        "Invalid email or password."
                ));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<CustomerOtpErrorResponse> handleInvalidRequest() {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new CustomerOtpErrorResponse(
                        "Invalid request. Check the email, mobile number, password, and required fields."
                ));
    }
}
