package com.code.backend.repository;

import com.code.backend.entity.PasswordResetChallenge;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Optional;

public interface PasswordResetChallengeRepository
        extends JpaRepository<PasswordResetChallenge, String> {

    @Query("""
            SELECT challenge.company.companyId
            FROM PasswordResetChallenge challenge
            WHERE challenge.resetRequestId = :resetRequestId
            """)
    Optional<Long> findCompanyIdByResetRequestId(
            @Param("resetRequestId") String resetRequestId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT challenge
            FROM PasswordResetChallenge challenge
            WHERE challenge.resetRequestId = :resetRequestId
            """)
    Optional<PasswordResetChallenge> findByIdForUpdate(
            @Param("resetRequestId") String resetRequestId
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE PasswordResetChallenge challenge
            SET challenge.status = :invalidatedStatus,
                challenge.otpHmac = null,
                challenge.otpExpiresAt = null,
                challenge.resendAvailableAt = null,
                challenge.resetTokenHmac = null,
                challenge.resetTokenExpiresAt = null
            WHERE challenge.company.companyId = :companyId
              AND challenge.resetRequestId <> :currentResetRequestId
              AND challenge.status IN :activeStatuses
            """)
    int invalidateOtherChallenges(
            @Param("companyId") Long companyId,
            @Param("currentResetRequestId") String currentResetRequestId,
            @Param("activeStatuses")
            Collection<PasswordResetChallenge.Status> activeStatuses,
            @Param("invalidatedStatus")
            PasswordResetChallenge.Status invalidatedStatus
    );
}
