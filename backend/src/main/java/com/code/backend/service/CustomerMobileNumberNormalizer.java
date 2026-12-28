package com.code.backend.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class CustomerMobileNumberNormalizer {

    private final String defaultCountryCode;

    public CustomerMobileNumberNormalizer(
            @Value("${warrantyhub.customer-otp.default-country-code:91}")
            String defaultCountryCode) {
        this.defaultCountryCode = defaultCountryCode;
    }

    public NormalizedMobileNumber normalize(String input) {
        if (input == null || input.isBlank()) {
            throw new IllegalArgumentException("A valid mobile number is required.");
        }

        String countryCode = defaultCountryCode.replaceAll("\\D", "");
        if (countryCode.isEmpty()) {
            throw new IllegalStateException(
                    "The customer OTP default country code is not configured."
            );
        }

        String compact = input.trim().replaceAll("[\\s().-]", "");
        if (compact.startsWith("+")) {
            compact = compact.substring(1);
        } else if (compact.startsWith("00")) {
            compact = compact.substring(2);
        }

        if (!compact.matches("[0-9]+")) {
            throw new IllegalArgumentException("Enter a valid mobile number.");
        }

        String nationalNumber;
        if (compact.length() == 10) {
            nationalNumber = compact;
        } else if (compact.length() == countryCode.length() + 10
                && compact.startsWith(countryCode)) {
            nationalNumber = compact.substring(countryCode.length());
        } else {
            throw new IllegalArgumentException(
                    "Enter a 10-digit mobile number with the configured country code."
            );
        }

        return new NormalizedMobileNumber(
                nationalNumber,
                countryCode + nationalNumber
        );
    }

    public record NormalizedMobileNumber(
            String nationalNumber,
            String internationalNumber
    ) {
    }
}
