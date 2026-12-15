package com.code.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CompleteCompanyRegistrationRequest(
        @NotBlank
        @Size(max = 36)
        String registrationId,

        @NotBlank
        @Size(min = 10, max = 72)
        @Pattern(
                regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*[0-9])(?=.*[^A-Za-z0-9]).+$",
                message = "Password must include uppercase, lowercase, a digit, and a special character"
        )
        String password,

        @NotBlank
        String confirmPassword
) {
}
