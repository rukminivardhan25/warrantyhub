
package com.code.backend.service;

import com.code.backend.dto.ProductRequest;
import com.code.backend.dto.ProductResponse;
import com.code.backend.entity.Company;
import com.code.backend.entity.CompanyProduct;
import com.code.backend.entity.ProductCategory;
import com.code.backend.repository.CompanyProductRepository;
import com.code.backend.repository.CompanyRepository;
import com.code.backend.repository.ProductCategoryRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CompanyProductService {

    private final CompanyRepository companyRepository;
    private final CompanyProductRepository companyProductRepository;
    private final ProductCategoryRepository categoryRepository;

    public CompanyProductService(
            CompanyRepository companyRepository,
            CompanyProductRepository companyProductRepository,
            ProductCategoryRepository categoryRepository) {

        this.companyRepository = companyRepository;
        this.companyProductRepository = companyProductRepository;
        this.categoryRepository = categoryRepository;
    }

    @Transactional

    public ProductResponse addProduct(
            String companyEmail,
            ProductRequest request) {

        // Find the logged-in company
        Company existingCompany = companyRepository
                .findByEmail(companyEmail)
                .orElseThrow(() ->
                        new EntityNotFoundException("Company not found"));

        // Lock the company row before generating a product code
        Company company = companyRepository
                .findByIdForUpdate(existingCompany.getCompanyId())
                .orElseThrow(() ->
                        new EntityNotFoundException("Company not found"));

        // Find and validate the selected category
        ProductCategory category = categoryRepository
                .findById(request.getCategoryId())
                .orElseThrow(() ->
                        new EntityNotFoundException("Category not found"));

        if (!category.isActive()) {
            throw new IllegalArgumentException(
                    "Selected category is inactive");
        }

        // Generate the company's next product code
        Long productNumber = company.getNextProductNumber();

        String productCode = String.format(
                "PROD-%04d", productNumber);

        // Create the product
        CompanyProduct product = new CompanyProduct();

        product.setCompany(company);
        product.setCategory(category);
        product.setProductName(request.getProductName());
        product.setModelNumber(request.getModelNumber());
        product.setProductCode(productCode);
        product.setDescription(request.getDescription());
        product.setWarrantyDuration(request.getWarrantyDuration());
        product.setWarrantyUnit(request.getWarrantyUnit());
        product.setStatus("ACTIVE");

        // Save the product
        CompanyProduct savedProduct =
                companyProductRepository.save(product);

        // Increment the next product number
        company.setNextProductNumber(productNumber + 1);

        companyRepository.save(company);

        // Return the response
        return new ProductResponse(
                savedProduct.getCompanyProductId(),
                savedProduct.getProductCode(),
                savedProduct.getProductName(),
                savedProduct.getModelNumber(),
                category.getCategoryName(),
                savedProduct.getDescription(),
                savedProduct.getWarrantyDuration(),
                savedProduct.getWarrantyUnit(),
                savedProduct.getStatus(),
                "Product registered successfully"
        );
    }
    @Transactional(readOnly = true)
    public List<ProductResponse> getCompanyProducts(String companyEmail) {

        // Find the logged-in company
        Company company = companyRepository
                .findByEmail(companyEmail)
                .orElseThrow(() ->
                        new EntityNotFoundException("Company not found"));

        // Retrieve products belonging to this company
        List<CompanyProduct> products =
                companyProductRepository.findByCompanyCompanyId(
                        company.getCompanyId());

        // Convert entities into response DTOs
        return products.stream()
                .map(product -> new ProductResponse(
                        product.getCompanyProductId(),
                        product.getProductCode(),
                        product.getProductName(),
                        product.getModelNumber(),
                        product.getCategory().getCategoryName(),
                        product.getDescription(),
                        product.getWarrantyDuration(),
                        product.getWarrantyUnit(),
                        product.getStatus(),
                        "Product retrieved successfully"
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public ProductResponse getProductById(
            String companyEmail,
            Long companyProductId) {

        // Find the logged-in company
        Company company = companyRepository
                .findByEmail(companyEmail)
                .orElseThrow(() ->
                        new EntityNotFoundException("Company not found"));

        // Find the product belonging to that company
        CompanyProduct product = companyProductRepository
                .findByCompanyCompanyIdAndCompanyProductId(
                        company.getCompanyId(),
                        companyProductId)
                .orElseThrow(() ->
                        new EntityNotFoundException("Product not found"));

        // Convert entity into response DTO
        return new ProductResponse(
                product.getCompanyProductId(),
                product.getProductCode(),
                product.getProductName(),
                product.getModelNumber(),
                product.getCategory().getCategoryName(),
                product.getDescription(),
                product.getWarrantyDuration(),
                product.getWarrantyUnit(),
                product.getStatus(),
                "Product retrieved successfully"
        );
    }

}
