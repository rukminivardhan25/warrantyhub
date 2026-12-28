package com.code.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResendPasswordResetOtpRequest(
        @NotBlank
        @Size(max = 36)
        String resetRequestId
) {
}
