package com.code.backend.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HexFormat;

@Service
public class CompanyRegistrationRateLimitService {

    @PersistenceContext
    private EntityManager entityManager;

    @Value("${warrantyhub.registration.rate-window-minutes:15}")
    private long windowMinutes;

    @Value("${warrantyhub.registration.email-limit:3}")
    private int emailLimit;

    @Value("${warrantyhub.registration.ip-limit:10}")
    private int ipLimit;

    @Value("${warrantyhub.password-reset.rate-window-minutes:15}")
    private long passwordResetWindowMinutes;

    @Value("${warrantyhub.password-reset.email-limit:3}")
    private int passwordResetEmailLimit;

    @Value("${warrantyhub.password-reset.ip-limit:10}")
    private int passwordResetIpLimit;

    @Value("${warrantyhub.customer-email-otp.rate-window-minutes:15}")
    private long customerEmailOtpWindowMinutes;

    @Value("${warrantyhub.customer-email-otp.email-limit:5}")
    private int customerEmailOtpEmailLimit;

    @Value("${warrantyhub.customer-email-otp.ip-limit:20}")
    private int customerEmailOtpIpLimit;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean recordAndCheck(String email, String ipAddress) {
        return recordAndCheck(
                "email:" + email,
                "ip:" + ipAddress,
                windowMinutes,
                emailLimit,
                ipLimit
        );
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean recordPasswordResetAndCheck(
            String email,
            String ipAddress) {
        return recordAndCheck(
                "password-reset:email:" + email,
                "password-reset:ip:" + ipAddress,
                passwordResetWindowMinutes,
                passwordResetEmailLimit,
                passwordResetIpLimit
        );
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean recordCustomerEmailOtpAndCheck(
            String email,
            String ipAddress) {
        return recordAndCheck(
                "customer-email-otp:email:" + email,
                "customer-email-otp:ip:" + ipAddress,
                customerEmailOtpWindowMinutes,
                customerEmailOtpEmailLimit,
                customerEmailOtpIpLimit
        );
    }

    private boolean recordAndCheck(
            String emailBucket,
            String ipBucket,
            long windowMinutes,
            int emailLimit,
            int ipLimit) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        Duration window = Duration.ofMinutes(windowMinutes);
        LocalDateTime cutoff = now.minus(window);

        recordBucket(emailBucket, now, cutoff);
        int emailRequests = getRequestCount(emailBucket);

        recordBucket(ipBucket, now, cutoff);
        int ipRequests = getRequestCount(ipBucket);

        entityManager.createNativeQuery("""
                DELETE FROM company_registration_rate_limits
                WHERE window_started_at < :retentionCutoff
                """)
                .setParameter("retentionCutoff", now.minusDays(1))
                .executeUpdate();

        return emailRequests <= emailLimit && ipRequests <= ipLimit;
    }

    private void recordBucket(
            String value,
            LocalDateTime now,
            LocalDateTime cutoff) {
        entityManager.createNativeQuery("""
                INSERT INTO company_registration_rate_limits
                    (bucket_key, window_started_at, request_count)
                VALUES (:bucketKey, :now, 1)
                ON DUPLICATE KEY UPDATE
                    request_count = IF(
                        window_started_at <= :cutoff,
                        1,
                        request_count + 1
                    ),
                    window_started_at = IF(
                        window_started_at <= :cutoff,
                        :now,
                        window_started_at
                    )
                """)
                .setParameter("bucketKey", hash(value))
                .setParameter("now", now)
                .setParameter("cutoff", cutoff)
                .executeUpdate();
    }

    private int getRequestCount(String value) {
        Number count = (Number) entityManager.createNativeQuery("""
                SELECT request_count
                FROM company_registration_rate_limits
                WHERE bucket_key = :bucketKey
                """)
                .setParameter("bucketKey", hash(value))
                .getSingleResult();
        return count.intValue();
    }

    private String hash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
