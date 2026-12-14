

package com.code.backend.controller;

import com.code.backend.dto.CompanyLoginRequest;
import com.code.backend.dto.CompanyRegistrationRequest;
import com.code.backend.dto.CompanyResponse;
import com.code.backend.dto.LoginResponse;
import com.code.backend.entity.Company;
import com.code.backend.service.CompanyService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/companies")
public class CompanyController {

    private final CompanyService companyService;

    public CompanyController(CompanyService companyService) {
        this.companyService = companyService;
    }

    // Company Registration
    @PostMapping("/register")
    public ResponseEntity<?> registerCompany(
            @Valid @RequestBody CompanyRegistrationRequest request) {

        Company company = new Company();

        company.setCompanyName(request.getCompanyName());
        company.setEmail(request.getEmail());
        company.setPassword(request.getPassword());
        company.setContactNumber(request.getContactNumber());

        try {
            Company savedCompany =
                    companyService.registerCompany(company);

            CompanyResponse response = new CompanyResponse(
                    savedCompany.getCompanyId(),
                    savedCompany.getCompanyName(),
                    savedCompany.getEmail(),
                    savedCompany.getContactNumber(),
                    "Company registered successfully"
            );

            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(response);

        } catch (IllegalArgumentException exception) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(exception.getMessage());
        }
    }

    // Company Login
    @PostMapping("/login")
    public ResponseEntity<?> loginCompany(
            @Valid @RequestBody CompanyLoginRequest request) {

        try {
            LoginResponse response =
                    companyService.loginCompany(
                            request.getEmail(),
                            request.getPassword()
                    );

            return ResponseEntity.ok(response);

        } catch (BadCredentialsException exception) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body("Invalid email or password");
        }
    }
}
