
package com.code.backend.repository;

import com.code.backend.entity.CompanyProduct;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
public interface CompanyProductRepository
        extends JpaRepository<CompanyProduct, Long> {

    List<CompanyProduct> findByCompanyCompanyId(Long companyId);

    Optional<CompanyProduct> findByCompanyCompanyIdAndProductCode(
            Long companyId,
            String productCode
    );
    Optional<CompanyProduct> findByCompanyCompanyIdAndCompanyProductId(
            Long companyId,
            Long companyProductId
    );
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT cp FROM CompanyProduct cp WHERE cp.companyProductId = :productId")
    Optional<CompanyProduct> findByIdForUpdate(
            @Param("productId") Long productId
    );
}
