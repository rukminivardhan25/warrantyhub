
package com.code.backend.filter;

import com.code.backend.service.JwtService;
import com.code.backend.entity.Company;
import com.code.backend.entity.Customer;
import com.code.backend.repository.CompanyRepository;
import com.code.backend.repository.CustomerRepository;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final CompanyRepository companyRepository;
    private final CustomerRepository customerRepository;

    public JwtAuthenticationFilter(
            JwtService jwtService,
            CompanyRepository companyRepository,
            CustomerRepository customerRepository) {
        this.jwtService = jwtService;
        this.companyRepository = companyRepository;
        this.customerRepository = customerRepository;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws ServletException, IOException {

        String authHeader =
                request.getHeader("Authorization");

        if (authHeader == null ||
                !authHeader.startsWith("Bearer ")) {

            filterChain.doFilter(request, response);
            return;
        }

        String token = authHeader.substring(7);

        if (jwtService.isTokenValid(token)) {

            Claims claims = jwtService.extractClaims(token);
            String subject = claims.getSubject();

            String userType = claims.get("userType", String.class);
            if (userType == null && claims.get("companyId") != null) {
                userType = "COMPANY";
            }

            if ("COMPANY".equals(userType) && isCurrentCompanyToken(claims)) {
                UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(
                                subject,
                                null,
                                List.of(new SimpleGrantedAuthority("ROLE_COMPANY"))
                        );

                authentication.setDetails(
                        new WebAuthenticationDetailsSource()
                                .buildDetails(request)
                );

                SecurityContextHolder.getContext()
                        .setAuthentication(authentication);
            } else if ("CUSTOMER".equals(userType)
                    && isCurrentCustomerToken(claims, subject)) {
                UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(
                                subject,
                                null,
                                List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER"))
                        );

                authentication.setDetails(
                        new WebAuthenticationDetailsSource()
                                .buildDetails(request)
                );

                SecurityContextHolder.getContext()
                        .setAuthentication(authentication);
            }
        }

        filterChain.doFilter(request, response);
    }

    private boolean isCurrentCompanyToken(Claims claims) {
        Object companyIdClaim = claims.get("companyId");
        if (companyIdClaim == null) {
            return false;
        }
        if (!(companyIdClaim instanceof Number companyId)) {
            return false;
        }

        Company company = companyRepository.findById(companyId.longValue())
                .orElse(null);
        if (company == null) {
            return false;
        }

        Object versionClaim = claims.get("tokenVersion");
        long tokenVersion = versionClaim instanceof Number number
                ? number.longValue()
                : 0L;
        long currentVersion = company.getTokenVersion() == null
                ? 0L
                : company.getTokenVersion();
        return tokenVersion == currentVersion;
    }

    private boolean isCurrentCustomerToken(Claims claims, String subject) {
        Object customerIdClaim = claims.get("customerId");
        if (!(customerIdClaim instanceof Number customerId)) {
            return false;
        }

        Customer customer = customerRepository.findById(customerId.longValue())
                .orElse(null);
        if (customer == null) {
            return false;
        }
        String customerEmail = customer.getEmail();
        return (customerEmail != null
                && customerEmail.equalsIgnoreCase(subject))
                || customer.getMobileNumber().equals(subject);
    }
}
