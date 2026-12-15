package com.code.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record VerifyCompanyRegistrationOtpRequest(
        @NotBlank
        @Size(max = 36)
        String registrationId,

        @NotBlank
        @Pattern(regexp = "[0-9]{8}", message = "OTP must contain 8 digits")
        String otp
) {
}
