package com.code.backend.dto;

public record CompanyRegistrationOtpResponse(
        boolean verified,
        boolean locked,
        String message
) {
}
