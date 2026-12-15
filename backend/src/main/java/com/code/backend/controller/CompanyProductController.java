
package com.code.backend.controller;

import com.code.backend.dto.ProductRequest;
import com.code.backend.dto.ProductResponse;
import com.code.backend.service.CompanyProductService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.List;
@RestController
@RequestMapping("/api/company/products")
public class CompanyProductController {

    private final CompanyProductService companyProductService;

    public CompanyProductController(
            CompanyProductService companyProductService) {
        this.companyProductService = companyProductService;
    }

    @PostMapping
    public ResponseEntity<ProductResponse> addProduct(
            @Valid @RequestBody ProductRequest request,
            Authentication authentication) {

        String companyEmail = authentication.getName();

        ProductResponse response =
                companyProductService.addProduct(
                        companyEmail, request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }
    @GetMapping
    public ResponseEntity<List<ProductResponse>> getCompanyProducts(
            Authentication authentication) {

        String companyEmail = authentication.getName();

        List<ProductResponse> products =
                companyProductService.getCompanyProducts(companyEmail);

        return ResponseEntity.ok(products);
    }

    @GetMapping("/{productId}")
    public ResponseEntity<ProductResponse> getProductById(
            @PathVariable Long productId,
            Authentication authentication) {

        String companyEmail = authentication.getName();

        ProductResponse response =
                companyProductService.getProductById(
                        companyEmail, productId);

        return ResponseEntity.ok(response);
    }

}
