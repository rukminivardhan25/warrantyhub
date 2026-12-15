package com.code.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResendCompanyRegistrationOtpRequest(
        @NotBlank
        @Size(max = 36)
        String registrationId
) {
}
