
package com.code.backend.dto;

public record ProductResponse(

        Long companyProductId,

        String productCode,

        String productName,

        String modelNumber,

        String categoryName,

        String description,

        Integer warrantyDuration,

        String warrantyUnit,

        String status,

        String message

) {}
