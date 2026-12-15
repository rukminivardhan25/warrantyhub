package com.code.backend.repository;

import com.code.backend.entity.PendingCompanyRegistration;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface PendingCompanyRegistrationRepository
        extends JpaRepository<PendingCompanyRegistration, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT registration
            FROM PendingCompanyRegistration registration
            WHERE registration.registrationId = :registrationId
            """)
    Optional<PendingCompanyRegistration> findByIdForUpdate(
            @Param("registrationId") String registrationId
    );
}
