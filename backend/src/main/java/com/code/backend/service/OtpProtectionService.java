package com.code.backend.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;

@Service
public class OtpProtectionService {

    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private final SecureRandom secureRandom = new SecureRandom();
    private final SecretKeySpec secretKey;

    public OtpProtectionService(
            @Value("${warrantyhub.registration.otp-hmac-secret}")
            String encodedSecret) {
        byte[] secretBytes;
        try {
            secretBytes = Base64.getDecoder().decode(encodedSecret);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException(
                    "OTP_HMAC_SECRET must be valid Base64", exception);
        }

        if (secretBytes.length < 32) {
            throw new IllegalStateException(
                    "OTP_HMAC_SECRET must decode to at least 32 bytes");
        }

        secretKey = new SecretKeySpec(secretBytes, HMAC_ALGORITHM);
    }

    public String generateOtp() {
        return String.format(
                Locale.ROOT,
                "%08d",
                secureRandom.nextInt(100_000_000)
        );
    }

    public String generateResetToken(String resetRequestId) {
        byte[] randomToken = new byte[32];
        secureRandom.nextBytes(randomToken);
        return resetRequestId + "."
                + Base64.getUrlEncoder().withoutPadding()
                .encodeToString(randomToken);
    }

    public byte[] calculateHmac(
            String registrationId,
            String email,
            String otp) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(secretKey);
            String value = registrationId + "\0" + email + "\0" + otp;
            return mac.doFinal(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("OTP protection is unavailable", exception);
        }
    }

    public boolean matches(
            byte[] expectedHmac,
            String registrationId,
            String email,
            String otp) {
        if (expectedHmac == null) {
            return false;
        }
        return MessageDigest.isEqual(
                expectedHmac,
                calculateHmac(registrationId, email, otp)
        );
    }

    public byte[] calculateResetTokenHmac(
            String resetRequestId,
            String email,
            String resetToken) {
        return calculateHmac(
                "password-reset-token:" + resetRequestId,
                email,
                resetToken
        );
    }

    public boolean matchesResetToken(
            byte[] expectedHmac,
            String resetRequestId,
            String email,
            String resetToken) {
        if (expectedHmac == null) {
            return false;
        }
        return MessageDigest.isEqual(
                expectedHmac,
                calculateResetTokenHmac(resetRequestId, email, resetToken)
        );
    }
}
