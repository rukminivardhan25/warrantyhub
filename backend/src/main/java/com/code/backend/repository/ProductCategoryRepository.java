
package com.code.backend.repository;

import com.code.backend.entity.ProductCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProductCategoryRepository
        extends JpaRepository<ProductCategory, Long> {

    List<ProductCategory> findByActiveTrue();
    boolean existsByCategoryCode(String categoryCode);

}
