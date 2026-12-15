package com.code.backend.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public class ProductBatchRequest {

    @NotNull(message = "Product ID is required")
    private Long companyProductId;

    @NotNull(message = "Quantity is required")
    @Min(value = 1, message = "Quantity must be at least 1")
    private Integer quantity;

    @NotNull(message = "Manufacturing date is required")
    private LocalDate manufacturingDate;

    private List<
            @NotBlank(message = "Serial number cannot be blank")
            @Size(max = 100, message = "Serial number cannot exceed 100 characters")
                    String
            > serialNumbers;

    public Long getCompanyProductId() {
        return companyProductId;
    }

    public void setCompanyProductId(Long companyProductId) {
        this.companyProductId = companyProductId;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public void setQuantity(Integer quantity) {
        this.quantity = quantity;
    }

    public LocalDate getManufacturingDate() {
        return manufacturingDate;
    }

    public void setManufacturingDate(LocalDate manufacturingDate) {
        this.manufacturingDate = manufacturingDate;
    }

    public List<String> getSerialNumbers() {
        return serialNumbers;
    }

    public void setSerialNumbers(List<String> serialNumbers) {
        this.serialNumbers = serialNumbers;
    }
}