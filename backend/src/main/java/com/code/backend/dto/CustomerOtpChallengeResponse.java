package com.code.backend.dto;

public record CustomerOtpChallengeResponse(
        String message,
        String challengeId
) {
}
