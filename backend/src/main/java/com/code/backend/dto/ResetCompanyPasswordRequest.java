package com.code.backend.dto;

import com.code.backend.validation.CompanyPasswordPolicy;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ResetCompanyPasswordRequest(
        @NotBlank
        @Size(max = 100)
        String resetToken,

        @NotBlank
        @Size(min = 10, max = 72)
        @Pattern(
                regexp = CompanyPasswordPolicy.PASSWORD_PATTERN,
                message = "Password must include uppercase, lowercase, a digit, and a special character"
        )
        String newPassword,

        @NotBlank
        String confirmPassword
) {
}
