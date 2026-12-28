package com.code.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record CustomerRegistrationVerificationRequest(
        @NotBlank String registrationRequestId,
        @NotBlank @Pattern(regexp = "[0-9]{8}") String otp
) {
}
