package com.code.backend.controller;

import com.code.backend.dto.ProductBatchRequest;
import com.code.backend.dto.ProductBatchResponse;
import com.code.backend.service.ProductBatchService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/company/product-batches")
public class ProductBatchController {

    private final ProductBatchService productBatchService;

    public ProductBatchController(ProductBatchService productBatchService) {
        this.productBatchService = productBatchService;
    }

    @PostMapping
    public ResponseEntity<ProductBatchResponse> registerBatch(
            @Valid @RequestBody ProductBatchRequest request,
            Authentication authentication) {

        ProductBatchResponse response =
                productBatchService.registerBatch(
                        authentication.getName(),
                        request
                );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }
}