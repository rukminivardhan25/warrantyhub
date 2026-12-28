package com.code.backend.repository;

import com.code.backend.entity.PendingCustomerRegistration;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface PendingCustomerRegistrationRepository
        extends JpaRepository<PendingCustomerRegistration, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT registration
            FROM PendingCustomerRegistration registration
            WHERE registration.registrationRequestId = :registrationRequestId
            """)
    Optional<PendingCustomerRegistration> findByIdForUpdate(
            @Param("registrationRequestId") String registrationRequestId
    );
}
