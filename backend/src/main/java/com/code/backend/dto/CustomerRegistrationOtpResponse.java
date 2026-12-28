package com.code.backend.dto;

public record CustomerRegistrationOtpResponse(
        String message,
        String registrationRequestId
) {
}
