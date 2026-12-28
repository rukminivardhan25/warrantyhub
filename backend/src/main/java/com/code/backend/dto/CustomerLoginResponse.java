
package com.code.backend.dto;

public record CustomerLoginResponse(
        String token,
        String tokenType,
        long expiresIn,
        Long customerId,
        String fullName,
        String mobileNumber,
        String email
) {
}
