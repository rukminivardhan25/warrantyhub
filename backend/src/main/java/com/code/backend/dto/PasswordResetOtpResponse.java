package com.code.backend.dto;

public record PasswordResetOtpResponse(
        boolean verified,
        String message,
        String resetToken
) {
}
