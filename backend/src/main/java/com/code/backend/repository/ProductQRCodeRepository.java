
package com.code.backend.repository;

import com.code.backend.entity.ProductQRCode;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ProductQRCodeRepository extends JpaRepository<ProductQRCode, Long> {

    Optional<ProductQRCode> findByQrIdentifier(String qrIdentifier);

    boolean existsByQrIdentifier(String qrIdentifier);

    Optional<ProductQRCode> findByProductUnit_UnitId(Long unitId);
}