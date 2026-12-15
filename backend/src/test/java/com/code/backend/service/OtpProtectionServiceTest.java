package com.code.backend.service;

import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OtpProtectionServiceTest {

    private static final String TEST_SECRET =
            Base64.getEncoder().encodeToString(new byte[32]);

    private final OtpProtectionService service =
            new OtpProtectionService(TEST_SECRET);

    @Test
    void generatedOtpAlwaysHasEightDigits() {
        assertTrue(service.generateOtp().matches("[0-9]{8}"));
    }

    @Test
    void hmacIsBoundToChallengeAndOtp() {
        byte[] hmac = service.calculateHmac(
                "challenge-a",
                "company@example.com",
                "01234567"
        );

        assertTrue(service.matches(
                hmac,
                "challenge-a",
                "company@example.com",
                "01234567"
        ));
        assertFalse(service.matches(
                hmac,
                "challenge-b",
                "company@example.com",
                "01234567"
        ));
        assertFalse(service.matches(
                hmac,
                "challenge-a",
                "company@example.com",
                "76543210"
        ));
    }
}
