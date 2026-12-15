package com.code.backend.service;

import com.code.backend.dto.ProductBatchRequest;
import com.code.backend.dto.ProductBatchResponse;
import com.code.backend.entity.Company;
import com.code.backend.entity.CompanyProduct;
import com.code.backend.entity.ProductBatch;
import com.code.backend.entity.ProductQRCode;
import com.code.backend.entity.ProductUnit;
import com.code.backend.repository.CompanyProductRepository;
import com.code.backend.repository.CompanyRepository;
import com.code.backend.repository.ProductBatchRepository;
import com.code.backend.repository.ProductQRCodeRepository;
import com.code.backend.repository.ProductUnitRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

@Service
public class ProductBatchService {

    private final CompanyRepository companyRepository;
    private final CompanyProductRepository companyProductRepository;
    private final ProductBatchRepository batchRepository;
    private final ProductUnitRepository unitRepository;
    private final ProductQRCodeRepository qrCodeRepository;
    private final GlobalUnitSequenceService sequenceService;

    public ProductBatchService(
            CompanyRepository companyRepository,
            CompanyProductRepository companyProductRepository,
            ProductBatchRepository batchRepository,
            ProductUnitRepository unitRepository,
            ProductQRCodeRepository qrCodeRepository,
            GlobalUnitSequenceService sequenceService) {

        this.companyRepository = companyRepository;
        this.companyProductRepository = companyProductRepository;
        this.batchRepository = batchRepository;
        this.unitRepository = unitRepository;
        this.qrCodeRepository = qrCodeRepository;
        this.sequenceService = sequenceService;
    }

    @Transactional
    public ProductBatchResponse registerBatch(
            String companyEmail,
            ProductBatchRequest request) {

        // Find the authenticated company
        Company company = companyRepository.findByEmail(companyEmail)
                .orElseThrow(() ->
                        new RuntimeException("Company not found"));

        // Validate serial numbers
        List<String> serialNumbers = request.getSerialNumbers();

        if (serialNumbers != null && !serialNumbers.isEmpty()) {

            if (serialNumbers.size() != request.getQuantity()) {
                throw new IllegalArgumentException(
                        "Number of serial numbers must match batch quantity");
            }

            if (new HashSet<>(serialNumbers).size() != serialNumbers.size()) {
                throw new IllegalArgumentException(
                        "Duplicate serial numbers are not allowed in a batch");
            }
        }

        // Lock the product model to prevent duplicate unit numbers
        CompanyProduct companyProduct =
                companyProductRepository.findByIdForUpdate(
                        request.getCompanyProductId()
                ).orElseThrow(() ->
                        new RuntimeException("Product model not found"));

        // Verify product ownership
        if (!companyProduct.getCompany().getCompanyId()
                .equals(company.getCompanyId())) {

            throw new RuntimeException(
                    "You are not authorized to register units for this product");
        }

        // Reserve product-specific unit numbers
        long firstUnitNumber =
                companyProduct.getNextUnitNumber() == null
                        ? 1L
                        : companyProduct.getNextUnitNumber();

        companyProduct.setNextUnitNumber(
                firstUnitNumber + request.getQuantity()
        );

        companyProductRepository.save(companyProduct);

        // Reserve globally unique sequence numbers
        long firstGlobalNumber =
                sequenceService.reserveSequenceRange(request.getQuantity());

        // Create the batch
        ProductBatch batch = new ProductBatch();
        batch.setCompanyProduct(companyProduct);
        batch.setQuantity(request.getQuantity());
        batch.setManufacturingDate(request.getManufacturingDate());

        batch = batchRepository.save(batch);

        // Generate individual product units
        List<ProductUnit> units = new ArrayList<>();

        String companyCode = company.getCompanyCode().replace("-", "");
        String productCode = companyProduct.getProductCode().replace("-", "");

        for (int i = 0; i < request.getQuantity(); i++) {

            long unitNumber = firstUnitNumber + i;
            long globalNumber = firstGlobalNumber + i;

            String globalProductId = String.format(
                    "WH-%s-%s-U%06d-G%09d",
                    companyCode,
                    productCode,
                    unitNumber,
                    globalNumber
            );

            ProductUnit unit = new ProductUnit();

            unit.setBatch(batch);
            unit.setGlobalProductId(globalProductId);

            unit.setUnitNumber(unitNumber);
            unit.setGlobalSequenceNumber(globalNumber);

            unit.setStatus("AVAILABLE");

            if (serialNumbers != null && !serialNumbers.isEmpty()) {
                unit.setSerialNumber(serialNumbers.get(i));
            }

            // Warranty dates remain NULL initially
            units.add(unit);
        }

        // Save all individual units
        List<ProductUnit> savedUnits = unitRepository.saveAll(units);

        // Generate one QR record for every product unit
        List<ProductQRCode> qrCodes = new ArrayList<>();

        for (ProductUnit unit : savedUnits) {

            ProductQRCode qrCode = new ProductQRCode();

            qrCode.setProductUnit(unit);
            qrCode.setQrIdentifier(unit.getGlobalProductId());
            qrCode.setQrStatus("ACTIVE");

            qrCodes.add(qrCode);
        }

        qrCodeRepository.saveAll(qrCodes);

        // Prepare response
        List<ProductBatchResponse.ProductUnitInfo> unitInfo =
                savedUnits.stream()
                        .map(unit ->
                                new ProductBatchResponse.ProductUnitInfo(
                                        unit.getUnitId(),
                                        unit.getGlobalProductId(),
                                        unit.getSerialNumber(),
                                        unit.getUnitNumber(),
                                        unit.getGlobalSequenceNumber(),
                                        unit.getStatus()
                                ))
                        .toList();

        return new ProductBatchResponse(
                batch.getBatchId(),
                companyProduct.getCompanyProductId(),
                batch.getQuantity(),
                batch.getManufacturingDate(),
                unitInfo,
                "Product batch registered successfully"
        );
    }
}
