package com.code.backend.service;

public record CompanyPasswordChangedEvent(Long companyId, String email) {
}
