
package com.code.backend.dto;

public record LoginResponse(
        String token,
        String tokenType,
        long expiresIn,
        Long companyId,
        String companyName,
        String email
) {}
