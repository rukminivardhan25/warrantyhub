package com.code.backend.repository;

import com.code.backend.entity.ProductBatch;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProductBatchRepository extends JpaRepository<ProductBatch, Long> {

    List<ProductBatch> findByCompanyProduct_CompanyProductId(Long companyProductId);
}