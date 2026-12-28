package com.code.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record CustomerOtpVerificationRequest(
        @NotBlank String challengeId,
        @NotBlank @Pattern(regexp = "[0-9]{8}") String otp
) {
}
