package com.code.backend.repository;

import com.code.backend.entity.ProductUnit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ProductUnitRepository extends JpaRepository<ProductUnit, Long> {

    List<ProductUnit> findByBatch_BatchId(Long batchId);

    Optional<ProductUnit> findByGlobalProductId(String globalProductId);

    boolean existsByGlobalProductId(String globalProductId);

    boolean existsByGlobalSequenceNumber(Long globalSequenceNumber);

    long countByBatch_CompanyProduct_CompanyProductId(Long companyProductId);
}