
package com.code.backend.service;

import com.code.backend.dto.LoginResponse;
import com.code.backend.entity.Company;
import com.code.backend.repository.CompanyRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;

@Service
public class CompanyService {

    private final CompanyRepository companyRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public CompanyService(
            CompanyRepository companyRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService) {

        this.companyRepository = companyRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    // Company Registration
    public Company registerCompany(Company company) {

        if (companyRepository.existsByEmail(company.getEmail())) {
            throw new IllegalArgumentException(
                    "Email is already registered!"
            );
        }

        String hashedPassword =
                passwordEncoder.encode(company.getPassword());

        company.setPassword(hashedPassword);

        return companyRepository.save(company);
    }

    // Company Login
    public LoginResponse loginCompany(
            String email,
            String password) {

        Company company = companyRepository.findByEmail(email)
                .orElseThrow(() ->
                        new BadCredentialsException(
                                "Invalid email or password"
                        )
                );

        boolean passwordMatches =
                passwordEncoder.matches(
                        password,
                        company.getPassword()
                );

        if (!passwordMatches) {
            throw new BadCredentialsException(
                    "Invalid email or password"
            );
        }

        String token = jwtService.generateToken(company);

        return new LoginResponse(
                token,
                "Bearer",
                jwtService.getExpiration() / 1000,
                company.getCompanyId(),
                company.getCompanyName(),
                company.getEmail()
        );
    }
}

