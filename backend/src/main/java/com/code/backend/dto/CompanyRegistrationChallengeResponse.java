package com.code.backend.dto;

public record CompanyRegistrationChallengeResponse(
        String message,
        String registrationId,
        String instructions
) {
}
