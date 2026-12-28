package com.code.backend.dto;

import jakarta.validation.constraints.NotBlank;

public record CustomerOtpResendRequest(@NotBlank String challengeId) {
}
