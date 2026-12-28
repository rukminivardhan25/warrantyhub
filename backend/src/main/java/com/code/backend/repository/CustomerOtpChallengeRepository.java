package com.code.backend.repository;

import com.code.backend.entity.CustomerOtpChallenge;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface CustomerOtpChallengeRepository
        extends JpaRepository<CustomerOtpChallenge, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT challenge
            FROM CustomerOtpChallenge challenge
            WHERE challenge.challengeId = :challengeId
            """)
    Optional<CustomerOtpChallenge> findByIdForUpdate(
            @Param("challengeId") String challengeId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT challenge
            FROM CustomerOtpChallenge challenge
            WHERE challenge.activeEmail = :email
            """)
    Optional<CustomerOtpChallenge> findActiveByEmailForUpdate(
            @Param("email") String email
    );
}
