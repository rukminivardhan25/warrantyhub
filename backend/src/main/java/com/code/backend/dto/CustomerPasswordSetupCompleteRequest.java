package com.code.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CustomerPasswordSetupCompleteRequest(
        @NotBlank String challengeId,
        @NotBlank @Size(min = 10, max = 72) String password,
        @NotBlank String confirmPassword
) {
}
