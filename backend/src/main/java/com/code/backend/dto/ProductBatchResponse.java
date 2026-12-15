package com.code.backend.dto;

import java.time.LocalDate;
import java.util.List;

public record ProductBatchResponse(

        Long batchId,

        Long companyProductId,

        Integer quantity,

        LocalDate manufacturingDate,

        List<ProductUnitInfo> units,

        String message

) {

    public record ProductUnitInfo(

            Long unitId,

            String globalProductId,

            String serialNumber,

            Long unitNumber,

            Long globalSequenceNumber,

            String status

    ) {}
}