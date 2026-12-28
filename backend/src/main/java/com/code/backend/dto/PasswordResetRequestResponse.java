package com.code.backend.dto;

public record PasswordResetRequestResponse(
        String message,
        String resetRequestId
) {
}
