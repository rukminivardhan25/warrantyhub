
package com.code.backend.controller;

import com.code.backend.entity.ProductCategory;
import com.code.backend.service.ProductCategoryService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/product-categories")
public class ProductCategoryController {

    private final ProductCategoryService categoryService;

    public ProductCategoryController(
            ProductCategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @GetMapping
    public List<ProductCategory> getActiveCategories() {
        return categoryService.getActiveCategories();
    }
}

