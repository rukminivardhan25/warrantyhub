package com.code.backend.validation;

import com.code.backend.service.CompanyRegistrationException;
import org.springframework.http.HttpStatus;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

public final class CompanyPasswordPolicy {

    public static final String PASSWORD_PATTERN =
            "^(?=.*[a-z])(?=.*[A-Z])(?=.*[0-9])(?=.*[^A-Za-z0-9]).+$";

    private static final Pattern POLICY =
            Pattern.compile(PASSWORD_PATTERN);

    private CompanyPasswordPolicy() {
    }

    public static void validate(String password, String confirmation) {
        if (password == null || confirmation == null
                || !password.equals(confirmation)) {
            throw new CompanyRegistrationException(
                    HttpStatus.BAD_REQUEST,
                    "Password and confirmation do not match.");
        }

        if (password.length() < 10
                || password.length() > 72
                || password.getBytes(StandardCharsets.UTF_8).length > 72
                || !POLICY.matcher(password).matches()) {
            throw new CompanyRegistrationException(
                    HttpStatus.BAD_REQUEST,
                    "Password must be 10-72 characters and include uppercase, lowercase, a digit, and a special character.");
        }
    }
}
