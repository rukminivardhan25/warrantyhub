
package com.code.backend.dto;

public record CompanyResponse(
        Long companyId,
        String companyName,
        String email,
        String contactNumber,
        String message
) {
}
