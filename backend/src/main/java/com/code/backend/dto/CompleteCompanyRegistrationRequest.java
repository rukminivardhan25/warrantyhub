package com.code.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import com.code.backend.validation.CompanyPasswordPolicy;

public record CompleteCompanyRegistrationRequest(
        @NotBlank
        @Size(max = 36)
        String registrationId,

        @NotBlank
        @Size(min = 10, max = 72)
        @Pattern(
                regexp = CompanyPasswordPolicy.PASSWORD_PATTERN,
                message = "Password must include uppercase, lowercase, a digit, and a special character"
        )
        String password,

        @NotBlank
        String confirmPassword
) {
}
