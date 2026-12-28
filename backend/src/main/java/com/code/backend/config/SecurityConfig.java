
package com.code.backend.config;

import com.code.backend.filter.JwtAuthenticationFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    public SecurityConfig(
            JwtAuthenticationFilter jwtAuthenticationFilter) {

        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http) throws Exception {

        http
                .csrf(csrf -> csrf.disable())

                .formLogin(form -> form.disable())

                .httpBasic(basic -> basic.disable())

                .sessionManagement(session ->
                        session.sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS
                        )
                )

                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/api/companies/register",
                                "/api/companies/register/verify-otp",
                                "/api/companies/register/resend-otp",
                                "/api/companies/register/complete",
                                "/api/companies/forgot-password",
                                "/api/companies/forgot-password/verify-otp",
                                "/api/companies/forgot-password/resend-otp",
                                "/api/companies/reset-password",
                                "/api/companies/login",
                                "/api/customer/register/request-otp",
                                "/api/customer/register/verify-otp",
                                "/api/customer/register/resend-otp",
                                "/api/customer/register/complete",
                                "/api/customer/login",
                                "/api/customer/password/setup/request-otp",
                                "/api/customer/password/setup/verify-otp",
                                "/api/customer/password/setup/resend-otp",
                                "/api/customer/password/setup/complete"
                        ).permitAll()
                        .requestMatchers("/api/customer/**").hasRole("CUSTOMER")
                        .requestMatchers(
                                "/api/company/**",
                                "/api/companies/**"
                        ).hasRole("COMPANY")
                        .requestMatchers("/api/product-categories/**").authenticated()
                        .anyRequest().authenticated()
                )

                .addFilterBefore(
                        jwtAuthenticationFilter,
                        UsernamePasswordAuthenticationFilter.class
                );

        return http.build();
    }
}
