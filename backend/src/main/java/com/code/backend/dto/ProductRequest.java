
package com.code.backend.dto;

import jakarta.validation.constraints.*;

public class ProductRequest {

    @NotNull(message = "Category ID is required")
    private Long categoryId;

    @NotBlank(message = "Product name is required")
    @Size(max = 150)
    private String productName;

    @NotBlank(message = "Model number is required")
    @Size(max = 100)
    private String modelNumber;

    @Size(max = 500)
    private String description;

    @NotNull(message = "Warranty duration is required")
    @Min(value = 1, message = "Warranty must be at least 1")
    private Integer warrantyDuration;

    @NotBlank(message = "Warranty unit is required")
    @Pattern(
            regexp = "DAYS|MONTHS|YEARS",
            message = "Warranty unit must be DAYS, MONTHS or YEARS"
    )
    private String warrantyUnit;


    // Getters and Setters

    public Long getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(Long categoryId) {
        this.categoryId = categoryId;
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
}
