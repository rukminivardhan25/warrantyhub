
package com.code.backend.repository;

import com.code.backend.entity.Company;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
public interface CompanyRepository extends JpaRepository<Company, Long> {

    Optional<Company> findByEmail(String email);

    @Query("SELECT c FROM Company c WHERE LOWER(c.email) = :email")
    Optional<Company> findByNormalizedEmail(
            @Param("email") String normalizedEmail
    );

    boolean existsByEmail(String email);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Company c WHERE c.companyId = :companyId")
    Optional<Company> findByIdForUpdate(
            @Param("companyId") Long companyId
    );
}
