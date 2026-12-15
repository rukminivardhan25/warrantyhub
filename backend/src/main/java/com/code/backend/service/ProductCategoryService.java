
package com.code.backend.service;

import com.code.backend.entity.ProductCategory;
import com.code.backend.repository.ProductCategoryRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ProductCategoryService {

    private final ProductCategoryRepository categoryRepository;

    public ProductCategoryService(
            ProductCategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    public List<ProductCategory> getActiveCategories() {
        return categoryRepository.findByActiveTrue();
    }
}
