package com.code.backend.filter;

import com.code.backend.entity.Company;
import com.code.backend.entity.Customer;
import com.code.backend.repository.CompanyRepository;
import com.code.backend.repository.CustomerRepository;
import com.code.backend.service.JwtService;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JwtAuthenticationFilterTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void rejectsCompanyTokenFromEarlierPasswordVersion() throws Exception {
        JwtService jwtService = mock(JwtService.class);
        CompanyRepository companyRepository = mock(CompanyRepository.class);
        CustomerRepository customerRepository = mock(CustomerRepository.class);
        Claims claims = mock(Claims.class);
        Company company = mock(Company.class);

        when(jwtService.isTokenValid("signed-token")).thenReturn(true);
        when(jwtService.extractClaims("signed-token")).thenReturn(claims);
        when(claims.getSubject()).thenReturn("owner@example.com");
        when(claims.get("companyId")).thenReturn(42L);
        when(claims.get("tokenVersion")).thenReturn(1L);
        when(companyRepository.findById(42L))
                .thenReturn(Optional.of(company));
        when(company.getTokenVersion()).thenReturn(2L);

        JwtAuthenticationFilter filter =
                new JwtAuthenticationFilter(
                        jwtService,
                        companyRepository,
                        customerRepository
                );
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer signed-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = (servletRequest, servletResponse) -> {
        };

        filter.doFilter(request, response, chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void acceptsPreResetCompanyTokenWithImplicitVersionZero() throws Exception {
        JwtService jwtService = mock(JwtService.class);
        CompanyRepository companyRepository = mock(CompanyRepository.class);
        CustomerRepository customerRepository = mock(CustomerRepository.class);
        Claims claims = mock(Claims.class);
        Company company = mock(Company.class);

        when(jwtService.isTokenValid("legacy-token")).thenReturn(true);
        when(jwtService.extractClaims("legacy-token")).thenReturn(claims);
        when(claims.getSubject()).thenReturn("owner@example.com");
        when(claims.get("companyId")).thenReturn(42L);
        when(companyRepository.findById(42L))
                .thenReturn(Optional.of(company));
        when(company.getTokenVersion()).thenReturn(0L);

        JwtAuthenticationFilter filter =
                new JwtAuthenticationFilter(
                        jwtService,
                        companyRepository,
                        customerRepository
                );
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer legacy-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = (servletRequest, servletResponse) -> {
        };

        filter.doFilter(request, response, chain);

        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
        assertEquals(
                "ROLE_COMPANY",
                SecurityContextHolder.getContext().getAuthentication()
                        .getAuthorities().iterator().next().getAuthority()
        );
    }

    @Test
    void customerTokenReceivesOnlyCustomerAuthority() throws Exception {
        JwtService jwtService = mock(JwtService.class);
        CompanyRepository companyRepository = mock(CompanyRepository.class);
        CustomerRepository customerRepository = mock(CustomerRepository.class);
        Claims claims = mock(Claims.class);
        Customer customer = mock(Customer.class);

        when(jwtService.isTokenValid("customer-token")).thenReturn(true);
        when(jwtService.extractClaims("customer-token")).thenReturn(claims);
        when(claims.getSubject()).thenReturn("9876543210");
        when(claims.get("userType", String.class)).thenReturn("CUSTOMER");
        when(claims.get("customerId")).thenReturn(7L);
        when(claims.get("companyId")).thenReturn(null);
        when(customerRepository.findById(7L)).thenReturn(Optional.of(customer));
        when(customer.getMobileNumber()).thenReturn("9876543210");

        JwtAuthenticationFilter filter =
                new JwtAuthenticationFilter(
                        jwtService,
                        companyRepository,
                        customerRepository
                );
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer customer-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = (servletRequest, servletResponse) -> {
        };

        filter.doFilter(request, response, chain);

        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
        assertEquals(
                "ROLE_CUSTOMER",
                SecurityContextHolder.getContext().getAuthentication()
                        .getAuthorities().iterator().next().getAuthority()
        );
        verify(companyRepository, never()).findById(42L);
    }

    @Test
    void customerEmailTokenReceivesOnlyCustomerAuthority() throws Exception {
        JwtService jwtService = mock(JwtService.class);
        CompanyRepository companyRepository = mock(CompanyRepository.class);
        CustomerRepository customerRepository = mock(CustomerRepository.class);
        Claims claims = mock(Claims.class);
        Customer customer = mock(Customer.class);

        when(jwtService.isTokenValid("customer-email-token")).thenReturn(true);
        when(jwtService.extractClaims("customer-email-token")).thenReturn(claims);
        when(claims.getSubject()).thenReturn("customer@example.com");
        when(claims.get("userType", String.class)).thenReturn("CUSTOMER");
        when(claims.get("customerId")).thenReturn(8L);
        when(claims.get("companyId")).thenReturn(null);
        when(customerRepository.findById(8L)).thenReturn(Optional.of(customer));
        when(customer.getEmail()).thenReturn("customer@example.com");

        JwtAuthenticationFilter filter =
                new JwtAuthenticationFilter(
                        jwtService,
                        companyRepository,
                        customerRepository
                );
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer customer-email-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = (servletRequest, servletResponse) -> {
        };

        filter.doFilter(request, response, chain);

        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
        assertEquals(
                "ROLE_CUSTOMER",
                SecurityContextHolder.getContext().getAuthentication()
                        .getAuthorities().iterator().next().getAuthority()
        );
        verify(companyRepository, never()).findById(42L);
    }

    @Test
    void tokenWithoutCompanyOrCustomerIdentityIsRejected() throws Exception {
        JwtService jwtService = mock(JwtService.class);
        CompanyRepository companyRepository = mock(CompanyRepository.class);
        CustomerRepository customerRepository = mock(CustomerRepository.class);
        Claims claims = mock(Claims.class);

        when(jwtService.isTokenValid("untyped-token")).thenReturn(true);
        when(jwtService.extractClaims("untyped-token")).thenReturn(claims);
        when(claims.getSubject()).thenReturn("someone");
        when(claims.get("userType", String.class)).thenReturn(null);
        when(claims.get("companyId")).thenReturn(null);

        JwtAuthenticationFilter filter =
                new JwtAuthenticationFilter(
                        jwtService,
                        companyRepository,
                        customerRepository
                );
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer untyped-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = (servletRequest, servletResponse) -> {
        };

        filter.doFilter(request, response, chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }
}
