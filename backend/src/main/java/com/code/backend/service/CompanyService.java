

package com.code.backend.service;

import com.code.backend.dto.LoginResponse;
import com.code.backend.entity.Company;
import com.code.backend.repository.CompanyRepository;
import com.code.backend.repository.CompanySequenceRepository;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CompanyService {

    private final CompanyRepository companyRepository;
    private final CompanySequenceRepository companySequenceRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public CompanyService(
            CompanyRepository companyRepository,
            CompanySequenceRepository companySequenceRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService) {

        this.companyRepository = companyRepository;
        this.companySequenceRepository = companySequenceRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    // Company Registration
    @Transactional
    public Company registerCompany(Company company) {

        if (companyRepository.existsByEmail(company.getEmail())) {
            throw new IllegalArgumentException(
                    "Email is already registered!"
            );
        }

        // Generate unique company number
        Long sequenceNumber =
                companySequenceRepository.generateNextSequence();

        String companyCode =
                String.format("CMP%04d", sequenceNumber);

        company.setCompanyCode(companyCode);

        // Initialize product numbering
        company.setNextProductNumber(1L);

        // Encode password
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
