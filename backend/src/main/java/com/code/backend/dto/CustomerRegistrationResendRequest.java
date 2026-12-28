package com.code.backend.dto;

import jakarta.validation.constraints.NotBlank;

public record CustomerRegistrationResendRequest(
        @NotBlank String registrationRequestId
) {
}
