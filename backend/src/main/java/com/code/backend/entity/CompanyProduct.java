

package com.code.backend.entity;

import jakarta.persistence.*;

@Entity
@Table(
        name = "company_products",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_company_product_code",
                        columnNames = {"company_id", "product_code"}
                )
        }
)
public class CompanyProduct {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long companyProductId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "company_id", nullable = false)
    private Company company;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id", nullable = false)
    private ProductCategory category;

    @Column(nullable = false, length = 150)
    private String productName;

    @Column(nullable = false, length = 100)
    private String modelNumber;

    @Column(nullable = false, length = 50)
    private String productCode;

    @Column(length = 500)
    private String description;

    @Column(nullable = false)
    private Integer warrantyDuration;

    @Column(nullable = false, length = 20)
    private String warrantyUnit;

    @Column(nullable = false, length = 20)
    private String status = "ACTIVE";

    @Column(nullable = false)
    private Long nextUnitNumber = 1L;
    // Getters and Setters

    public Long getCompanyProductId() {
        return companyProductId;
    }

    public void setCompanyProductId(Long companyProductId) {
        this.companyProductId = companyProductId;
    }

    public Company getCompany() {
        return company;
    }

    public void setCompany(Company company) {
        this.company = company;
    }

    public ProductCategory getCategory() {
        return category;
    }

    public void setCategory(ProductCategory category) {
        this.category = category;
    }

    public String getProductName() {
        return productName;
    }

    public void setProductName(String productName) {
        this.productName = productName;
    }

    public String getModelNumber() {
        return modelNumber;
    }

    public void setModelNumber(String modelNumber) {
        this.modelNumber = modelNumber;
    }

    public String getProductCode() {
        return productCode;
    }

    public void setProductCode(String productCode) {
        this.productCode = productCode;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Integer getWarrantyDuration() {
        return warrantyDuration;
    }

    public void setWarrantyDuration(Integer warrantyDuration) {
        this.warrantyDuration = warrantyDuration;
    }

    public String getWarrantyUnit() {
        return warrantyUnit;
    }

    public void setWarrantyUnit(String warrantyUnit) {
        this.warrantyUnit = warrantyUnit;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
    public Long getNextUnitNumber() {
        return nextUnitNumber;
    }

    public void setNextUnitNumber(Long nextUnitNumber) {
        this.nextUnitNumber = nextUnitNumber;
    }
}

