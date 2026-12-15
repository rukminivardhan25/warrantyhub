package com.code.backend.entity;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(
        name = "product_units",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_global_product_id",
                        columnNames = "global_product_id"
                ),
                @UniqueConstraint(
                        name = "uk_global_sequence",
                        columnNames = "global_sequence_number"
                )
        }
)
public class ProductUnit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long unitId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "batch_id", nullable = false)
    private ProductBatch batch;

    @Column(nullable = false, unique = true, length = 100)
    private String globalProductId;

    @Column(length = 100)
    private String serialNumber;

    @Column(nullable = false)
    private Long unitNumber;

    @Column(nullable = false, unique = true)
    private Long globalSequenceNumber;

    private LocalDate warrantyStartDate;

    private LocalDate warrantyEndDate;

    @Column(nullable = false, length = 20)
    private String status = "AVAILABLE";

    public Long getUnitId() {
        return unitId;
    }

    public void setUnitId(Long unitId) {
        this.unitId = unitId;
    }

    public ProductBatch getBatch() {
        return batch;
    }

    public void setBatch(ProductBatch batch) {
        this.batch = batch;
    }

    public String getGlobalProductId() {
        return globalProductId;
    }

    public void setGlobalProductId(String globalProductId) {
        this.globalProductId = globalProductId;
    }

    public String getSerialNumber() {
        return serialNumber;
    }

    public void setSerialNumber(String serialNumber) {
        this.serialNumber = serialNumber;
    }

    public Long getUnitNumber() {
        return unitNumber;
    }

    public void setUnitNumber(Long unitNumber) {
        this.unitNumber = unitNumber;
    }

    public Long getGlobalSequenceNumber() {
        return globalSequenceNumber;
    }

    public void setGlobalSequenceNumber(Long globalSequenceNumber) {
        this.globalSequenceNumber = globalSequenceNumber;
    }

    public LocalDate getWarrantyStartDate() {
        return warrantyStartDate;
    }

    public void setWarrantyStartDate(LocalDate warrantyStartDate) {
        this.warrantyStartDate = warrantyStartDate;
    }

    public LocalDate getWarrantyEndDate() {
        return warrantyEndDate;
    }

    public void setWarrantyEndDate(LocalDate warrantyEndDate) {
        this.warrantyEndDate = warrantyEndDate;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}